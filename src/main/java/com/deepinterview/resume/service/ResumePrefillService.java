package com.deepinterview.resume.service;

import com.deepinterview.document.BlockKind;
import com.deepinterview.document.DocumentBlock;
import com.deepinterview.document.LayoutAnalyzer;
import com.deepinterview.resume.domain.Duty;
import com.deepinterview.resume.domain.ResumeContent;
import com.deepinterview.resume.domain.ResumeSection;
import com.deepinterview.resume.domain.SectionCategory;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * 章节预填：把识别出的章节内容映射成统一的结构化简历内容（resume.v3）。
 *
 * <p>这一步完全确定，不依赖模型。目标是让用户从「全部手敲」变成「确认 + 微调」——
 * 即使没有 AI 解析也能用。识别不准的地方由用户在确认页修正。
 */
@Component
public class ResumePrefillService {

    /** 年份，如 2023、2023.06。 */
    private static final Pattern YEAR = Pattern.compile("(19|20)\\d{2}");

    /** 行内分隔符（单元格/字段之间的间隔）。 */
    private static final Pattern PART_SEPARATOR = Pattern.compile("\\s*(?:\\||｜|·|‧|\\t|•)\\s*|\\s{2,}");

    /** 技能名前可能出现的动词前缀。 */
    private static final String[] SKILL_PREFIXES = {"熟练使用", "熟练掌握", "熟悉", "掌握", "了解", "精通", "熟练"};

    /** 量化成果的特征词。 */
    private static final String[] QUANTIFIED_HINTS = {"提升", "降低", "下降", "增长", "优化", "倍", "%", "ms", "qps", "tps"};

    /** 手机号（允许 +86 前缀与空格/连字符分隔）。 */
    private static final Pattern PHONE = Pattern.compile("(?:\\+?86[-\\s]?)?1[3-9]\\d{9}");

    /** 邮箱。 */
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");

    /** 证书/奖项里的日期。 */
    private static final Pattern CERT_DATE = Pattern.compile("(19|20)\\d{2}[年./-]?\\d{0,2}月?");

    /** 两段日期组成的区间（YYYY - YYYY）。 */
    private static final Pattern YEAR_RANGE =
            Pattern.compile("^\\s*((?:19|20)\\d{2})\\s*[-–—~～至到]\\s*((?:19|20)\\d{2})\\s*$");

    /** 单个日期，含可选月份。 */
    private static final Pattern SINGLE_DATE = Pattern.compile(
            "((?:19|20)\\d{2})(?:\\s*[年./-]\\s*(\\d{1,2}))?");

    /**
     * 按章节生成预填内容。
     */
    public ResumeContent prefill(List<ResumeSection> sections) {
        List<String> skills = new ArrayList<>();
        List<ResumeContent.Project> projects = new ArrayList<>();
        List<ResumeContent.WorkExperience> workExperiences = new ArrayList<>();
        List<ResumeContent.Education> educations = new ArrayList<>();
        List<ResumeContent.Certificate> certificates = new ArrayList<>();
        List<ResumeContent.FollowupCandidate> followups = new ArrayList<>();
        String summary = null;

        for (ResumeSection section : sections) {
            switch (section.category()) {
                case SKILL -> skills.addAll(collectSkills(section.blocks()));
                case PROJECT -> projects.addAll(parseProjects(section));
                case WORK -> workExperiences.addAll(parseWorkExperiences(section, ResumeContent.WorkExperience.FULL_TIME));
                case INTERNSHIP -> workExperiences.addAll(
                        parseWorkExperiences(section, ResumeContent.WorkExperience.INTERNSHIP));
                case EDUCATION -> educations.addAll(parseEducations(section));
                case AWARD -> certificates.addAll(parseCertificates(section));
                case SUMMARY -> {
                    if (summary == null) {
                        summary = section.text().strip();
                    }
                }
                default -> {
                    // 其他类别不预填，保留在章节预览里由用户手动处理
                }
            }
        }
        Basic basic = parseBasicInfo(sections);

        return new ResumeContent(
                ResumeContent.SCHEMA_VERSION,
                basic.name(),
                basic.phone(),
                basic.email(),
                basic.birthDate(),
                basic.location(),
                educations,
                workExperiences,
                projects,
                distinct(skills),
                certificates,
                summary,
                followups);
    }

    /**
     * 基本信息：从开头无标题的抬头以及「基本信息/联系方式」章节里提取
     * 姓名、手机号、邮箱、出生日期、居住地。其他内容（性别、年龄等）一律不取。
     */
    private Basic parseBasicInfo(List<ResumeSection> sections) {
        StringBuilder headerText = new StringBuilder();
        boolean recognizedSeen = false;
        for (ResumeSection section : sections) {
            if (section.category() == SectionCategory.CONTACT) {
                appendSectionText(headerText, section);
            } else if (!recognizedSeen && section.category() == SectionCategory.OTHER) {
                // 最开头、还没出现正式章节标题的部分（通常是姓名、联系方式抬头）
                appendSectionText(headerText, section);
            } else {
                recognizedSeen = true;
            }
        }
        String text = headerText.toString().strip();
        if (text.isEmpty()) {
            return new Basic(null, null, null, null, null);
        }
        String phone = firstMatch(PHONE, text);
        String email = firstMatch(EMAIL, text);

        String name = null;
        String birthDate = null;
        String location = null;
        for (String rawLine : text.split("\\R")) {
            String line = stripBullet(rawLine).strip();
            if (line.isEmpty()) {
                continue;
            }
            if (name == null) {
                String labeled = labelValue(line, "姓名");
                if (labeled != null) {
                    name = labeled;
                } else if (line.length() <= 24 && !line.contains("@") && !PHONE.matcher(line).find()
                        && !line.toLowerCase(Locale.ROOT).contains("简历")) {
                    // 「何文斌 - Java后端开发」这种抬头：第一段是姓名
                    String[] parts = line.split("\\s*[-–—|｜]\\s*");
                    if (parts.length > 0 && parts[0].length() <= 16) {
                        name = parts[0].strip();
                    }
                }
            }
            if (birthDate == null) {
                birthDate = labelValue(line, "出生日期");
                if (birthDate == null) {
                    birthDate = labelValue(line, "出生年月");
                }
                if (birthDate == null) {
                    birthDate = labelValue(line, "生日");
                }
            }
            if (location == null) {
                location = labelValue(line, "居住地");
                if (location == null) {
                    location = labelValue(line, "现居地");
                }
                if (location == null) {
                    location = labelValue(line, "现居住地");
                }
                if (location == null) {
                    location = labelValue(line, "所在地");
                }
            }
        }
        return new Basic(name, phone, email, birthDate, location);
    }

    private void appendSectionText(StringBuilder builder, ResumeSection section) {
        if (section.heading() != null && !section.heading().isBlank()) {
            builder.append(section.heading()).append('\n');
        }
        if (!section.blocks().isEmpty()) {
            builder.append(section.text()).append('\n');
        }
    }

    private String firstMatch(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group().strip() : null;
    }

    private String labelValue(String line, String label) {
        Matcher matcher = Pattern.compile(label + "\\s*[:：]\\s*([^\\s|｜,，;；]+)").matcher(line);
        return matcher.find() ? matcher.group(1).strip() : null;
    }

    /**
     * 技能：按行取，再按中英文分隔符拆开。
     */
    private List<String> collectSkills(List<DocumentBlock> blocks) {
        List<String> skills = new ArrayList<>();
        for (DocumentBlock block : blocks) {
            String text = stripBullet(block.text());
            if (text.isEmpty()) {
                continue;
            }
            int colon = text.indexOf('：');
            if (colon < 0) {
                colon = text.indexOf(':');
            }
            if (colon > 0 && colon <= 16) {
                // 「Java语言：熟练掌握 Java 基础、集合、异常……」这种按分类写的技能：
                // 取冒号前的分类名，再抽取剩余部分里的英文技术名词，避免把整句话当成技能。
                String category = text.substring(0, colon).strip();
                if (!category.isEmpty()) {
                    skills.add(category);
                }
                Matcher tokenMatcher = Pattern.compile("[A-Za-z][A-Za-z0-9+#./-]{1,}")
                        .matcher(text.substring(colon + 1));
                while (tokenMatcher.find()) {
                    String token = tokenMatcher.group();
                    if (token.length() <= 24) {
                        skills.add(token);
                    }
                }
                continue;
            }
            for (String part : text.split("[、，,；;]")) {
                String value = stripSkillPrefix(part.trim());
                if (!value.isEmpty() && value.length() <= 30) {
                    skills.add(value);
                }
            }
        }
        return skills;
    }

    /**
     * 项目：按「含时间区间」切分条目，明细行归入职责，量化结果归入成果。
     */
    private List<ResumeContent.Project> parseProjects(ResumeSection section) {
        List<ResumeContent.Project> projects = new ArrayList<>();
        for (Entry entry : splitEntries(section.blocks())) {
            if (entry.title().isBlank() && entry.details().isEmpty()) {
                continue;
            }
            List<Duty> duties = new ArrayList<>();
            List<ResumeContent.Achievement> achievements = new ArrayList<>();
            for (String detail : entry.details()) {
                if (looksQuantified(detail)) {
                    achievements.add(new ResumeContent.Achievement(detail, null));
                } else {
                    Duty duty = Duty.fromLegacy(detail);
                    // 跳过「个人职责：」这类没有说明的空壳
                    if (!duty.detail().isBlank()) {
                        duties.add(duty);
                    }
                }
            }
            String period = findPeriod(entry.title());
            String role = findRole(entry.title());
            projects.add(new ResumeContent.Project(
                    cleanTitle(entry.title()), role, period, List.of(), duties, achievements));
        }
        return projects;
    }

    /**
     * 工作 / 实习经历：每条一行，拆出公司、岗位与起止时间。
     */
    private List<ResumeContent.WorkExperience> parseWorkExperiences(ResumeSection section, String type) {
        List<ResumeContent.WorkExperience> result = new ArrayList<>();
        for (Entry entry : splitEntries(section.blocks())) {
            String title = entry.title();
            if (title.isBlank()) {
                continue;
            }
            String period = findPeriod(title);
            String[] range = splitPeriod(period);
            String description = entry.details().isEmpty() ? null : String.join("\n", entry.details());
            result.add(new ResumeContent.WorkExperience(
                    findCompany(title), findPosition(title), range[0], range[1], type, description));
        }
        return result;
    }

    /**
     * 教育经历：学校 / 专业 / 时间 / 学历。
     */
    private List<ResumeContent.Education> parseEducations(ResumeSection section) {
        List<ResumeContent.Education> result = new ArrayList<>();
        for (Entry entry : splitEntries(section.blocks())) {
            String title = entry.title();
            if (title.isBlank()) {
                continue;
            }
            List<String> parts = new ArrayList<>();
            for (String part : splitParts(title)) {
                if (looksLikePeriod(part)) {
                    continue;
                }
                for (String sub : part.split("\\s+[-–—|｜]\\s+")) {
                    if (!sub.isBlank()) {
                        parts.add(sub.strip());
                    }
                }
            }
            String school = null;
            String degree = null;
            String major = null;
            String period = findPeriod(title);
            for (String part : parts) {
                if (school == null && part.matches(".*(大学|学院|学校|University|College).*")) {
                    school = part;
                } else if (degree == null && part.matches(".*(本科|硕士|博士|大专|学士|研究生|Master|Bachelor).*")) {
                    Matcher degreeMatcher = Pattern.compile(
                            "(全日制)?\\s*(本科|硕士|博士|大专|学士|研究生|Master|Bachelor|PhD)").matcher(part);
                    if (degreeMatcher.find()) {
                        degree = degreeMatcher.group().strip();
                        String remaining = part.replace(degreeMatcher.group(), "")
                                .replaceAll("[（(][^）)]*[）)]", "").strip();
                        if (!remaining.isBlank()) {
                            major = remaining;
                        }
                    } else {
                        degree = part;
                    }
                } else if (major == null && part.matches(".*(专业|工程|科学|技术|管理|计算机|软件).*")) {
                    major = part;
                }
            }
            if (school == null && !parts.isEmpty()) {
                school = parts.get(0);
            }
            result.add(new ResumeContent.Education(school, major, period, degree));
        }
        return result;
    }

    /**
     * 证书与获奖：每行一条，拆出名称与日期。
     */
    private List<ResumeContent.Certificate> parseCertificates(ResumeSection section) {
        List<ResumeContent.Certificate> result = new ArrayList<>();
        for (DocumentBlock block : section.blocks()) {
            String text = stripBullet(block.text());
            if (text.isBlank()) {
                continue;
            }
            String date = firstMatch(CERT_DATE, text);
            String name = date == null ? text : text.replace(date, "").strip();
            result.add(new ResumeContent.Certificate(name, date, null));
        }
        return result;
    }

    /**
     * 把章节内容切成条目：出现时间区间或独立标题行时开启新条目。
     */
    private List<Entry> splitEntries(List<DocumentBlock> blocks) {
        List<Entry> entries = new ArrayList<>();
        Entry current = null;
        for (DocumentBlock block : blocks) {
            String text = stripBullet(block.text());
            if (text.isEmpty()) {
                continue;
            }
            boolean newEntry = current == null
                    || looksLikePeriod(text)
                    || (block.kind() == BlockKind.LIST_ITEM && current.hasContent() && looksLikeTitle(text));
            if (newEntry) {
                current = new Entry(text);
                entries.add(current);
            } else {
                current.details.add(text);
            }
        }
        return entries;
    }

    private boolean looksLikeTitle(String text) {
        return text.contains("|") || text.contains("｜") || text.length() <= 30;
    }

    private boolean looksQuantified(String text) {
        if (!YEAR.matcher(text).find() && !text.matches(".*\\d+(\\.\\d+)?\\s*(%|ms|s|倍|万|千|亿).*")) {
            return false;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        for (String hint : QUANTIFIED_HINTS) {
            if (lower.contains(hint)) {
                return true;
            }
        }
        return false;
    }

    private boolean looksLikePeriod(String text) {
        // 「2024年02月 - 2024年04月」「2025.03-2025.09」「2019-2023」「2024年至今」
        // 年份后面必须紧跟 年/月/./- 等分隔符，且整段还要有时间区间连接词，
        // 避免把「性能从 500QPS 提升到 2000QPS」这种正文误判成时间区间。
        String lower = text.toLowerCase(Locale.ROOT);
        boolean hasYearPrefix = lower.matches(".*(?:19|20)\\d{2}\\s*[年./\\-].*");
        if (!hasYearPrefix) {
            return false;
        }
        return lower.matches(".*(?:年|[-–—~～至到]|至今|present|now).*");
    }

    private String findPeriod(String text) {
        for (String part : splitParts(text)) {
            if (looksLikePeriod(part)) {
                return part;
            }
        }
        return null;
    }

    /**
     * 把时间区间拆成 startDate / endDate，统一为 YYYY-MM（无法拆则保留原样）。
     */
    private String[] splitPeriod(String period) {
        if (period == null || period.isBlank()) {
            return new String[]{null, null};
        }
        Matcher range = YEAR_RANGE.matcher(period);
        if (range.matches()) {
            return new String[]{range.group(1), range.group(2)};
        }
        List<String> dates = new ArrayList<>();
        Matcher matcher = SINGLE_DATE.matcher(period);
        while (matcher.find()) {
            String year = matcher.group(1);
            String month = matcher.group(2);
            if (month == null || month.isBlank()) {
                dates.add(year);
            } else {
                dates.add(year + "-" + (month.length() == 1 ? "0" + month : month));
            }
            if (dates.size() == 2) {
                break;
            }
        }
        String start = dates.isEmpty() ? period.strip() : dates.get(0);
        String end = dates.size() > 1 ? dates.get(1) : null;
        if (end == null && period.toLowerCase(Locale.ROOT).matches(".*(至今|今|present|now).*")) {
            end = "至今";
        }
        return new String[]{start, end};
    }

    private String findRole(String text) {
        for (String part : splitParts(text)) {
            if (part.matches(".*(工程师|经理|主管|负责人|开发|实习生|架构师|总监|技术负责人|owner|lead|developer|engineer|intern).*")
                    || part.toLowerCase(Locale.ROOT)
                    .matches(".*(owner|lead|developer|engineer|intern).*")) {
                return part;
            }
        }
        return null;
    }

    private String findPosition(String text) {
        String role = findRole(text);
        if (role != null) {
            return role;
        }
        for (String part : splitParts(text)) {
            if ((part.matches(".*(实习生|后端|前端|开发|测试|产品|运营|算法|设计).*")
                    || part.toLowerCase(Locale.ROOT).matches(".*(intern|engineer).*"))
                    && !looksLikePeriod(part)) {
                return part;
            }
        }
        return null;
    }

    private String findCompany(String text) {
        for (String part : splitParts(text)) {
            if (part.matches(".*(公司|集团|科技|有限|银行|网络|工作室|证券|研究院|Inc|Ltd|Corp).*")) {
                return part;
            }
        }
        return null;
    }

    private List<String> splitParts(String text) {
        List<String> parts = new ArrayList<>();
        for (String part : PART_SEPARATOR.split(text)) {
            String value = part.trim();
            if (!value.isEmpty()) {
                parts.add(value);
            }
        }
        return parts;
    }

    private String stripBullet(String text) {
        String value = text.strip();
        int index = 0;
        while (index < value.length()) {
            char c = value.charAt(index);
            if (Character.isWhitespace(c) || "•·▪◦●○■□*–—-".indexOf(c) >= 0
                    || LayoutAnalyzer.isBulletLike(c)) {
                index++;
            } else {
                break;
            }
        }
        return value.substring(index).strip();
    }

    private String stripSkillPrefix(String value) {
        String result = value;
        for (String prefix : SKILL_PREFIXES) {
            if (result.startsWith(prefix)) {
                result = result.substring(prefix.length()).strip();
                break;
            }
        }
        return result;
    }

    private String cleanTitle(String title) {
        String value = stripBullet(title);
        for (String part : splitParts(value)) {
            if (!looksLikePeriod(part) && !YEAR.matcher(part).find()) {
                return part.strip();
            }
        }
        return value.strip();
    }

    private List<String> distinct(List<String> values) {
        Set<String> unique = new LinkedHashSet<>(values);
        return new ArrayList<>(unique);
    }

    /**
     * 从抬头里提取到的基本信息。
     */
    private record Basic(String name, String phone, String email, String birthDate, String location) {
    }

    /**
     * 章节内的条目。
     */
    private static final class Entry {

        private final String title;
        private final List<String> details = new ArrayList<>();

        private Entry(String title) {
            this.title = title;
        }

        String title() {
            return title;
        }

        List<String> details() {
            return details;
        }

        boolean hasContent() {
            return !title.isBlank() || !details.isEmpty();
        }
    }
}
