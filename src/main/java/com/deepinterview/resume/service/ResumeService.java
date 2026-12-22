package com.deepinterview.resume.service;

import com.deepinterview.ai.service.AiClientRouter;
import com.deepinterview.document.DocumentTextExtractorRegistry;
import com.deepinterview.document.ExtractedDocument;
import com.deepinterview.document.LayoutAnalysis;
import com.deepinterview.document.LayoutAnalyzer;
import com.deepinterview.document.SourceType;
import com.deepinterview.resume.domain.Resume;
import com.deepinterview.resume.domain.ResumeContent;
import com.deepinterview.resume.domain.ResumeSection;
import com.deepinterview.resume.domain.ResumeSectionData;
import com.deepinterview.resume.domain.ResumeSourceType;
import com.deepinterview.resume.domain.ResumeStatus;
import com.deepinterview.resume.mapper.ResumeMapper;
import com.deepinterview.resume.web.ResumeDetailResponse;
import com.deepinterview.resume.web.ResumeQuotaResponse;
import com.deepinterview.resume.web.ResumeSectionResponse;
import com.deepinterview.resume.web.ResumeSummaryResponse;
import com.deepinterview.storage.LocalFileStorage;
import com.deepinterview.storage.domain.StoredFile;
import com.deepinterview.storage.mapper.StoredFileMapper;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * 简历版本管理：上传、提取原文、章节识别与预填、编辑、确认、派生新版本与删除。
 *
 * <p>第一步只做确定性的文件处理与章节预填；AI 结构化解析是后续步骤，
 * 届时会在进入 DRAFT 之前插入 PARSING 阶段，接口与前端契约保持不变。
 */
@Service
public class ResumeService {

    private static final String PURPOSE_RESUME = "RESUME";
    private static final String DEFAULT_NAME = "未命名简历";

    private final ResumeMapper resumeMapper;
    private final StoredFileMapper storedFileMapper;
    private final LocalFileStorage fileStorage;
    private final DocumentTextExtractorRegistry extractorRegistry;
    private final LayoutAnalyzer layoutAnalyzer;
    private final ResumeSectionDetector sectionDetector;
    private final ResumePrefillService prefillService;
    private final ResumeParseJob resumeParseJob;
    private final AiClientRouter aiClientRouter;
    private final ResumeFileValidator fileValidator;
    private final ObjectMapper objectMapper;
    private final int maxPerUser;

    public ResumeService(ResumeMapper resumeMapper, StoredFileMapper storedFileMapper,
                         LocalFileStorage fileStorage, DocumentTextExtractorRegistry extractorRegistry,
                         LayoutAnalyzer layoutAnalyzer, ResumeSectionDetector sectionDetector,
                         ResumePrefillService prefillService, ResumeParseJob resumeParseJob,
                         AiClientRouter aiClientRouter,
                         ResumeFileValidator fileValidator,
                        ObjectMapper objectMapper,
                        @Value("${app.resume.max-per-user:10}") int maxPerUser) {
        this.resumeMapper = resumeMapper;
        this.storedFileMapper = storedFileMapper;
        this.fileStorage = fileStorage;
        this.extractorRegistry = extractorRegistry;
        this.layoutAnalyzer = layoutAnalyzer;
        this.sectionDetector = sectionDetector;
        this.prefillService = prefillService;
        this.resumeParseJob = resumeParseJob;
        this.aiClientRouter = aiClientRouter;
        this.fileValidator = fileValidator;
        this.objectMapper = objectMapper;
        this.maxPerUser = maxPerUser;
    }

    /**
     * 上传简历文件（PDF / DOCX）。文本提取失败时仍保留版本，状态为 PARSE_FAILED，
     * 用户可以基于提示手动填写内容。
     */
    @Transactional
    public ResumeDetailResponse uploadFile(Long userId, MultipartFile file, String requestedName) {
        SourceType sourceType = fileValidator.validate(file);
        ensureWithinLimit(userId);
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new InvalidResumeException("读取上传文件失败，请重试");
        }

        String storageKey = "resumes/" + userId + "/" + UUID.randomUUID().toString().replace("-", "")
                + "." + sourceType.extension();
        try {
            fileStorage.store(storageKey, content);
        } catch (IOException e) {
            throw new InvalidResumeException("保存简历文件失败，请重试");
        }

        String originalName = sanitizeOriginalName(file.getOriginalFilename());
        storedFileMapper.insert(new StoredFile(null, userId, PURPOSE_RESUME, originalName, storageKey,
                sourceType.contentType(), (long) content.length, sha256Hex(content), null));
        StoredFile saved = storedFileMapper.findByStorageKey(storageKey);
        Long fileId = saved == null ? null : saved.id();

        String name = resolveName(requestedName, originalName);
        ExtractedDocument extracted;
        try {
            extracted = extractorRegistry.require(sourceType).extract(content);
        } catch (RuntimeException e) {
            return insertVersion(userId, name, toSourceType(sourceType), fileId, null,
                    ResumeStatus.PARSE_FAILED, "解析失败，请检查文件是否损坏", null, null);
        }
        if (extracted.suspiciousScan()) {
            return insertVersion(userId, name, toSourceType(sourceType), fileId, null,
                    ResumeStatus.PARSE_FAILED,
                    "这份文件里几乎没有可提取的文字，可能是扫描件或图片版简历，请改用「粘贴文本」方式上传",
                    null, null);
        }

        LayoutAnalysis layout = layoutAnalyzer.analyze(extracted.blocks());
        List<ResumeSection> sections = sectionDetector.detect(layout);
        ResumeContent prefill = prefillService.prefill(sections);
        return insertVersion(userId, name, toSourceType(sourceType), fileId, layout.plainText(),
                ResumeStatus.DRAFT, null, writeSections(sections), writeContent(prefill));
    }

    /**
     * 用粘贴的文本创建简历版本。文本没有版面信息，因此没有章节识别与预填。
     */
    @Transactional
    public ResumeDetailResponse createFromText(Long userId, String text, String requestedName) {
        if (text == null || text.isBlank()) {
            throw new InvalidResumeException("简历内容不能为空");
        }
        String normalized = text.replace("\r\n", "\n").trim();
        if (normalized.length() > 200_000) {
            throw new InvalidResumeException("简历文本过长，请精简后再试");
        }
        ensureWithinLimit(userId);
        String name = resolveName(requestedName, null);
        return insertVersion(userId, name, ResumeSourceType.TEXT, null, normalized,
                ResumeStatus.DRAFT, null, null, writeContent(ResumeContent.empty()));
    }

    @Transactional(readOnly = true)
    public List<ResumeSummaryResponse> list(Long userId) {
        return resumeMapper.findAllByUserId(userId).stream().map(this::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public ResumeQuotaResponse quota(Long userId) {
        return new ResumeQuotaResponse(resumeMapper.countByUserId(userId), maxPerUser);
    }

    @Transactional(readOnly = true)
    public ResumeDetailResponse get(Long userId, Long id) {
        return toDetail(requireResume(userId, id));
    }

    /**
     * 保存修改：名称与结构化内容。
     *
     * <p>DRAFT / PARSE_FAILED 保存为草稿；READY 版本也可以直接修改，
     * 保存后同时更新 draft_json 与 confirmed_json，版本保持可用。
     */
    @Transactional
    public ResumeDetailResponse updateDraft(Long userId, Long id, String name, ResumeContent content) {
        Resume existing = requireResume(userId, id);
        if (existing.status() == ResumeStatus.PARSING) {
            throw new ResumeConflictException("简历正在解析中，请稍候再修改");
        }
        // content 为空表示只修改名称，保留当前内容
        ResumeContent normalized = (content == null
                ? readContent(existing.draftJson())
                : content).normalized();
        String newName = name == null || name.isBlank() ? existing.name() : name.trim();
        String contentJson = writeContent(normalized);
        boolean ready = existing.status() == ResumeStatus.READY;
        if (ready && !normalized.hasContent()) {
            throw new InvalidResumeException("可用简历的内容不能全部为空；如不再需要可以删除这个版本");
        }
        Resume updated = new Resume(existing.id(), existing.userId(), newName, existing.status(),
                existing.sourceType(), existing.fileId(), existing.rawText(),
                contentJson, ready ? contentJson : existing.confirmedJson(), existing.sectionsJson(),
                existing.parentId(), ready ? LocalDateTime.now() : existing.confirmedAt(), existing.parseError(),
                existing.createdAt(), existing.updatedAt());
        resumeMapper.updateContent(updated);
        return toDetail(requireResume(userId, id));
    }

    /**
     * 确认保存：把未确认的草稿内容确认为可用于面试的 READY 版本。
     */
    @Transactional
    public ResumeDetailResponse confirm(Long userId, Long id) {
        Resume existing = requireResume(userId, id);
        if (existing.status() == ResumeStatus.PARSING) {
            throw new ResumeConflictException("简历正在解析中，请稍候再确认");
        }
        if (!existing.status().confirmable()) {
            throw new ResumeConflictException("该简历已确认，不能重复确认");
        }
        ResumeContent draft = readContent(existing.draftJson());
        if (!draft.hasContent()) {
            throw new InvalidResumeException("请先填写简历内容再确认保存");
        }
        String confirmedJson = writeContent(draft);
        Resume confirmed = new Resume(existing.id(), existing.userId(), existing.name(),
                ResumeStatus.READY, existing.sourceType(), existing.fileId(), existing.rawText(),
                existing.draftJson(), confirmedJson, existing.sectionsJson(), existing.parentId(),
                LocalDateTime.now(), null, existing.createdAt(), existing.updatedAt());
        resumeMapper.confirm(confirmed);
        return toDetail(requireResume(userId, id));
    }

    /**
     * 基于已有版本派生新版本：复制已确认内容为草稿，用户修改后重新确认。
     */
    @Transactional
    public ResumeDetailResponse createVersion(Long userId, Long id, String requestedName) {
        Resume source = requireResume(userId, id);
        ensureWithinLimit(userId);
        String sourceContent = source.confirmedJson() != null && !source.confirmedJson().isBlank()
                ? source.confirmedJson()
                : source.draftJson();
        String name = resolveName(requestedName, null);
        Resume created = new Resume(null, userId, name, ResumeStatus.DRAFT, source.sourceType(),
                null, source.rawText(), sourceContent, null, source.sectionsJson(), source.id(),
                null, null, null, null);
        resumeMapper.insert(created);
        return toDetail(requireResume(userId, resumeMapper.lastInsertId()));
    }

    /**
     * 触发 AI 解析。异步执行，立即返回；前端轮询简历详情查看进度。
     *
     * <p>READY 版本也可以重新解析，解析结果仍为草稿（DRAFT），需要用户重新确认。
     * 不加事务：状态更新需要先提交，异步任务才能读到 PARSING 状态。
     */
    public ResumeDetailResponse startParse(Long userId, Long id) {
        Resume existing = requireResume(userId, id);
        if (existing.status() == ResumeStatus.PARSING) {
            throw new ResumeConflictException("简历正在解析中，请稍候");
        }
        if (existing.rawText() == null || existing.rawText().isBlank()) {
            throw new InvalidResumeException("这份简历没有原文，无法进行 AI 解析");
        }
        aiClientRouter.requireConfigured(userId);
        resumeMapper.updateParseResult(id, userId, existing.draftJson(), ResumeStatus.PARSING, null);
        resumeParseJob.parse(userId, id);
        return toDetail(requireResume(userId, id));
    }

    /**
     * 校验当前用户的简历数量上限；达到上限时抛出 409。
     *
     * <p>先锁住用户行再以锁定读取数，避免并发创建把简历数量突破上限。
     */
    private void ensureWithinLimit(Long userId) {
        resumeMapper.lockUserForResumeCreation(userId);
        if (resumeMapper.lockResumeIdsByUserId(userId).size() >= maxPerUser) {
            throw new ResumeLimitExceededException(maxPerUser);
        }
    }

    /**
     * 对指定章节重新生成预填内容，供前端「填入表单」使用。
     */
    @Transactional(readOnly = true)
    public ResumeContent prefillSection(Long userId, Long id, int sectionIndex) {
        Resume resume = requireResume(userId, id);
        List<ResumeSection> sections = readSections(resume.sectionsJson());
        if (sectionIndex < 0 || sectionIndex >= sections.size()) {
            throw new ResumeNotFoundException("章节不存在");
        }
        return prefillService.prefill(List.of(sections.get(sectionIndex)));
    }

    /**
     * 删除简历版本：同步清理原始文件与元数据。历史面试保留自己的快照，不受影响。
     */
    @Transactional
    public void delete(Long userId, Long id) {
        Resume existing = requireResume(userId, id);
        resumeMapper.deleteByIdAndUserId(id, userId);
        if (existing.fileId() != null) {
            StoredFile storedFile = storedFileMapper.findById(existing.fileId());
            if (storedFile != null && userId.equals(storedFile.userId())) {
                storedFileMapper.deleteByStorageKeyAndUserId(storedFile.storageKey(), userId);
                try {
                    fileStorage.delete(storedFile.storageKey());
                } catch (RuntimeException ignored) {
                    // 磁盘文件清理失败不影响数据库一致性
                }
            }
        }
    }

    private ResumeDetailResponse insertVersion(Long userId, String name, ResumeSourceType sourceType,
                                                Long fileId, String rawText, ResumeStatus status,
                                                String parseError, String sectionsJson, String draftJson) {
        Resume resume = new Resume(null, userId, name, status, sourceType, fileId, rawText,
                draftJson, null, sectionsJson, null, null, parseError, null, null);
        resumeMapper.insert(resume);
        return toDetail(requireResume(userId, resumeMapper.lastInsertId()));
    }

    private Resume requireResume(Long userId, Long id) {
        Resume resume = resumeMapper.findByIdAndUserId(id, userId);
        if (resume == null) {
            throw new ResumeNotFoundException("简历版本不存在或已被删除");
        }
        return resume;
    }

    private ResumeSummaryResponse toSummary(Resume resume) {
        return new ResumeSummaryResponse(
                resume.id(), resume.name(), resume.status().name(), resume.sourceType().name(),
                resume.fileId(), resume.rawText() != null && !resume.rawText().isBlank(),
                resume.status().editable(), resume.parseError(), resume.parentId(),
                resume.confirmedAt(), resume.createdAt(), resume.updatedAt());
    }

    private ResumeDetailResponse toDetail(Resume resume) {
        List<ResumeSection> sections = readSections(resume.sectionsJson());
        List<ResumeSectionResponse> sectionResponses = new ArrayList<>();
        for (int i = 0; i < sections.size(); i++) {
            ResumeSection section = sections.get(i);
            sectionResponses.add(new ResumeSectionResponse(
                    i,
                    section.heading(),
                    section.category(),
                    section.columnIndex(),
                    section.text(),
                    section.blocks().stream().map(block -> block.text()).toList()));
        }
        return new ResumeDetailResponse(
                resume.id(), resume.name(), resume.status().name(), resume.sourceType().name(),
                resume.fileId(), resume.rawText(),
                readContent(resume.draftJson()),
                readContent(resume.confirmedJson()),
                sectionResponses,
                resume.status().editable(), resume.parseError(), resume.parentId(),
                resume.confirmedAt(), resume.createdAt(), resume.updatedAt());
    }

    private ResumeContent readContent(String json) {
        if (json == null || json.isBlank()) {
            return ResumeContent.empty();
        }
        try {
            return objectMapper.readValue(json, ResumeContent.class).normalized();
        } catch (JacksonException e) {
            return ResumeContent.empty();
        }
    }

    private String writeContent(ResumeContent content) {
        try {
            return objectMapper.writeValueAsString(content.normalized());
        } catch (JacksonException e) {
            throw new IllegalStateException("序列化简历内容失败", e);
        }
    }

    private String writeSections(List<ResumeSection> sections) {
        List<ResumeSectionData> data = new ArrayList<>();
        for (ResumeSection section : sections) {
            List<ResumeSectionData.SectionBlock> blocks = new ArrayList<>();
            for (var block : section.blocks()) {
                blocks.add(new ResumeSectionData.SectionBlock(
                        block.text(), block.kind(), block.indentLevel()));
            }
            data.add(new ResumeSectionData(section.heading(), section.category(), section.columnIndex(), blocks));
        }
        try {
            return objectMapper.writeValueAsString(data);
        } catch (JacksonException e) {
            throw new IllegalStateException("序列化章节结构失败", e);
        }
    }

    /**
     * 读取已保存的章节结构，并还原成可供预填使用的形式。
     */
    private List<ResumeSection> readSections(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<ResumeSectionData> data = objectMapper.readValue(json,
                    new tools.jackson.core.type.TypeReference<List<ResumeSectionData>>() {
                    });
            List<ResumeSection> sections = new ArrayList<>();
            for (ResumeSectionData item : data) {
                List<com.deepinterview.document.DocumentBlock> blocks = new ArrayList<>();
                for (ResumeSectionData.SectionBlock block : item.blocks()) {
                    blocks.add(new com.deepinterview.document.DocumentBlock(
                            block.text(), block.kind(), 0f, false, 0f, 0f, 0f, block.indentLevel()));
                }
                sections.add(new ResumeSection(item.heading(), item.category(), blocks, item.columnIndex()));
            }
            return sections;
        } catch (JacksonException e) {
            return List.of();
        }
    }

    private static ResumeSourceType toSourceType(SourceType sourceType) {
        return switch (sourceType) {
            case PDF -> ResumeSourceType.PDF;
            case DOCX -> ResumeSourceType.DOCX;
            case TEXT -> ResumeSourceType.TEXT;
        };
    }

    private static String resolveName(String requestedName, String originalFileName) {
        if (requestedName != null && !requestedName.isBlank()) {
            String trimmed = requestedName.trim();
            return trimmed.length() > 100 ? trimmed.substring(0, 100) : trimmed;
        }
        if (originalFileName != null && !originalFileName.isBlank()) {
            int dot = originalFileName.lastIndexOf('.');
            String base = dot > 0 ? originalFileName.substring(0, dot) : originalFileName;
            if (!base.isBlank()) {
                return base.length() > 100 ? base.substring(0, 100) : base;
            }
        }
        return DEFAULT_NAME;
    }

    private static String sanitizeOriginalName(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_NAME;
        }
        String normalized = raw.replace('\\', '/');
        int slash = normalized.lastIndexOf('/');
        String name = slash >= 0 ? normalized.substring(slash + 1) : normalized;
        name = name.replaceAll("[\\r\\n\\t\\u0000-\\u001F]", "").trim();
        if (name.isEmpty()) {
            return DEFAULT_NAME;
        }
        return name.length() > 255 ? name.substring(0, 255) : name;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 算法不可用", e);
        }
    }

    /**
     * 供上层复用：判断用户是否已有可用简历。
     */
    @Transactional(readOnly = true)
    public boolean hasReadyResume(Long userId) {
        return resumeMapper.countReadyByUserId(userId) > 0;
    }

    /**
     * 状态文本，供前端展示（后端保持与前端一致，避免两处维护）。
     */
    public static String statusText(String status) {
        if (status == null) {
            return "未知";
        }
        return switch (status.toUpperCase(Locale.ROOT)) {
            case "PARSING" -> "解析中";
            case "DRAFT" -> "待确认";
            case "READY" -> "可用";
            case "PARSE_FAILED" -> "解析失败";
            default -> status;
        };
    }
}
