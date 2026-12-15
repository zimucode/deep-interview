package com.deepinterview.resume;

import static org.assertj.core.api.Assertions.assertThat;

import com.deepinterview.document.DocumentBlock;
import com.deepinterview.document.ExtractedDocument;
import com.deepinterview.document.LayoutAnalysis;
import com.deepinterview.document.LayoutAnalyzer;
import com.deepinterview.document.PdfTextExtractor;
import com.deepinterview.document.DocxTextExtractor;
import com.deepinterview.resume.domain.ResumeContent;
import com.deepinterview.resume.domain.ResumeSection;
import com.deepinterview.resume.domain.SectionCategory;
import com.deepinterview.resume.service.ResumePrefillService;
import com.deepinterview.resume.service.ResumeSectionDetector;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.junit.jupiter.api.Test;

/**
 * 版面感知提取与章节识别的单元测试。
 */
class ResumeLayoutTests {

    private final PdfTextExtractor pdfExtractor = new PdfTextExtractor();
    private final DocxTextExtractor docxExtractor = new DocxTextExtractor();
    private final LayoutAnalyzer layoutAnalyzer = new LayoutAnalyzer();
    private final ResumeSectionDetector sectionDetector = new ResumeSectionDetector();
    private final ResumePrefillService prefillService = new ResumePrefillService();

    @Test
    void singleColumnPdfKeepsOneColumnAndFindsSections() throws IOException {
        byte[] pdf = singleColumnPdf();

        ExtractedDocument extracted = pdfExtractor.extract(pdf);
        LayoutAnalysis layout = layoutAnalyzer.analyze(extracted.blocks());

        assertThat(layout.columnCount()).isEqualTo(1);
        List<ResumeSection> sections = sectionDetector.detect(layout);
        assertThat(sections).extracting(ResumeSection::category)
                .contains(SectionCategory.EDUCATION, SectionCategory.PROJECT, SectionCategory.SKILL);
    }

    @Test
    void twoColumnPdfIsSplitIntoTwoColumnsWithoutInterleaving() throws IOException {
        byte[] pdf = twoColumnPdf();

        ExtractedDocument extracted = pdfExtractor.extract(pdf);
        LayoutAnalysis layout = layoutAnalyzer.analyze(extracted.blocks());

        assertThat(layout.columnCount()).isEqualTo(2);
        // 左栏与右栏的标题不能被拼到同一行
        assertThat(layout.plainText()).doesNotContain("Education Skills");
        assertThat(layout.plainText()).contains("Education").contains("Skills");

        List<ResumeSection> sections = sectionDetector.detect(layout);
        assertThat(sections).extracting(ResumeSection::category)
                .contains(SectionCategory.EDUCATION, SectionCategory.SKILL, SectionCategory.PROJECT,
                        SectionCategory.AWARD);
        // 左栏的项目章节内容不应混进右栏的证书章节
        ResumeSection projectSection = sections.stream()
                .filter(section -> section.category() == SectionCategory.PROJECT)
                .findFirst()
                .orElseThrow();
        assertThat(projectSection.text()).contains("Order Center").doesNotContain("Oracle OCP");
    }

    @Test
    void prefillMapsSectionsToStructuredContent() throws IOException {
        byte[] pdf = twoColumnPdf();

        ExtractedDocument extracted = pdfExtractor.extract(pdf);
        LayoutAnalysis layout = layoutAnalyzer.analyze(extracted.blocks());
        List<ResumeSection> sections = sectionDetector.detect(layout);
        ResumeContent content = prefillService.prefill(sections);

        assertThat(content.skills()).contains("Java", "Spring Boot", "MySQL");
        assertThat(content.projects()).hasSize(1);
        assertThat(content.projects().get(0).name()).isEqualTo("Order Center");
        assertThat(content.projects().get(0).period()).isEqualTo("2025.03-2025.09");
        assertThat(content.projects().get(0).duties())
                .anyMatch(duty -> duty.toText().contains("Designed the main order flow with idempotency"));
        assertThat(content.educations()).hasSize(1);
        assertThat(content.educations().get(0).school()).isEqualTo("Zhejiang University");
        assertThat(content.educations().get(0).period()).isEqualTo("2019-2023");
    }

    @Test
    void docxHeadingsBecomeSections() throws IOException {
        byte[] docx = docxWithHeadings();

        ExtractedDocument extracted = docxExtractor.extract(docx);
        LayoutAnalysis layout = layoutAnalyzer.analyze(extracted.blocks());
        List<ResumeSection> sections = sectionDetector.detect(layout);

        assertThat(sections).extracting(ResumeSection::heading)
                .contains("Education", "Skills", "Projects");
        assertThat(sections).extracting(ResumeSection::category)
                .contains(SectionCategory.EDUCATION, SectionCategory.SKILL, SectionCategory.PROJECT);

        ResumeContent content = prefillService.prefill(sections);
        assertThat(content.skills()).contains("Java", "Redis");
        assertThat(content.projects()).hasSize(1);
        assertThat(content.projects().get(0).name()).isEqualTo("Order Center");
    }

    @Test
    void bulletLinesAreRecognizedAsListItems() throws IOException {
        byte[] pdf = singleColumnPdf();

        ExtractedDocument extracted = pdfExtractor.extract(pdf);
        LayoutAnalysis layout = layoutAnalyzer.analyze(extracted.blocks());
        boolean hasListItem = layout.ordered().stream()
                .anyMatch(block -> block.kind() == com.deepinterview.document.BlockKind.LIST_ITEM);
        assertThat(hasListItem).isTrue();
    }

    @Test
    void headerAndRightAlignedDatesStayInOneColumn() throws IOException {
        byte[] pdf = rightAlignedDatesPdf();

        ExtractedDocument extracted = pdfExtractor.extract(pdf);
        LayoutAnalysis layout = layoutAnalyzer.analyze(extracted.blocks());

        // 右对齐的日期不能被当成第二栏，抬头也不能丢
        assertThat(layout.columnCount()).isEqualTo(1);
        assertThat(layout.plainText()).contains("Zhang San").contains("13800138000")
                .contains("zhangsan@example.com");
        assertThat(layout.plainText()).contains("Zhejiang University").contains("2023.09 - 2027.06");

        List<ResumeSection> sections = sectionDetector.detect(layout);
        assertThat(sections).extracting(ResumeSection::category)
                .contains(SectionCategory.EDUCATION, SectionCategory.AWARD,
                        SectionCategory.SKILL, SectionCategory.INTERNSHIP, SectionCategory.PROJECT);

        ResumeContent content = prefillService.prefill(sections);
        assertThat(content.name()).isEqualTo("Zhang San");
        assertThat(content.phone()).isEqualTo("13800138000");
        assertThat(content.email()).isEqualTo("zhangsan@example.com");
        assertThat(content.educations()).hasSize(1);
        assertThat(content.educations().get(0).school()).contains("Zhejiang University");
        assertThat(content.educations().get(0).degree()).isEqualTo("Bachelor");
        assertThat(content.educations().get(0).period()).isEqualTo("2023.09 - 2027.06");
        assertThat(content.certificates()).hasSize(1);
        assertThat(content.certificates().get(0).name()).contains("Lanqiao Cup");
        assertThat(content.skills()).contains("Java", "Spring Boot", "MySQL");
        assertThat(content.workExperiences()).hasSize(1);
        ResumeContent.WorkExperience internship = content.workExperiences().get(0);
        assertThat(internship.company()).isEqualTo("Example Technology Ltd");
        assertThat(internship.position()).contains("Intern");
        assertThat(internship.startDate()).isEqualTo("2024-07");
        assertThat(internship.endDate()).isEqualTo("2024-08");
        assertThat(internship.type()).isEqualTo(ResumeContent.WorkExperience.INTERNSHIP);
        assertThat(internship.description()).contains("idempotent order interface");
        assertThat(content.projects()).isNotEmpty();
    }

    @Test
    void multiPagePdfKeepsPageOrderAndParsesWorkType() throws IOException {
        byte[] pdf = twoPagePdf();

        ExtractedDocument extracted = pdfExtractor.extract(pdf);
        assertThat(extracted.blocks()).anyMatch(block -> block.page() == 1);
        assertThat(extracted.blocks()).anyMatch(block -> block.page() == 2);

        LayoutAnalysis layout = layoutAnalyzer.analyze(extracted.blocks());
        String text = layout.plainText();
        // 第 2 页的内容必须整体排在第 1 页之后，不能被 y 坐标穿插
        assertThat(text.indexOf("Education")).isLessThan(text.indexOf("Work Experience"));
        assertThat(text.indexOf("Java, MySQL")).isLessThan(text.indexOf("Work Experience"));

        List<ResumeSection> sections = sectionDetector.detect(layout);
        ResumeContent content = prefillService.prefill(sections);
        assertThat(content.workExperiences()).hasSize(1);
        ResumeContent.WorkExperience work = content.workExperiences().get(0);
        assertThat(work.type()).isEqualTo(ResumeContent.WorkExperience.FULL_TIME);
        assertThat(work.company()).isEqualTo("Example Technology Ltd");
        assertThat(work.startDate()).isEqualTo("2025-01");
        assertThat(work.endDate()).isEqualTo("至今");
    }

    // ------------------------------------------------------------------ 文档构造

    private static byte[] rightAlignedDatesPdf() throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                text(stream, 16, true, 200, 760, "Zhang San");
                text(stream, 9, false, 200, 738, "13800138000 zhangsan@example.com");
                text(stream, 14, true, 40, 700, "Education");
                text(stream, 10, false, 40, 680, "Zhejiang University  Software Engineering  Bachelor");
                text(stream, 10, false, 430, 680, "2023.09 - 2027.06");
                text(stream, 14, true, 40, 640, "Certificates");
                text(stream, 10, false, 40, 620, "2024 Lanqiao Cup Provincial Second Prize");
                text(stream, 14, true, 40, 590, "Skills");
                text(stream, 10, false, 40, 570, "Java, Spring Boot, MySQL");
                text(stream, 14, true, 40, 540, "Internship Experience");
                text(stream, 10, false, 40, 520,
                        "Example Technology Ltd  Java Backend Intern  2024.07 - 2024.08");
                text(stream, 10, false, 55, 500, "- Built idempotent order interface");
                text(stream, 14, true, 40, 470, "Projects");
                text(stream, 10, false, 40, 450, "Asyncflow  Backend Owner  2024.02 - 2024.04");
                text(stream, 10, false, 55, 430, "- Designed async task framework with retry");
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }

    private static byte[] twoPagePdf() throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDPage first = new PDPage(PDRectangle.A4);
            document.addPage(first);
            try (PDPageContentStream stream = new PDPageContentStream(document, first)) {
                text(stream, 14, true, 40, 760, "Education");
                text(stream, 10, false, 40, 738, "Zhejiang University  Software Engineering  Bachelor");
                text(stream, 10, false, 430, 738, "2021.09 - 2025.06");
                text(stream, 14, true, 40, 700, "Skills");
                text(stream, 10, false, 40, 680, "Java, MySQL");
            }
            PDPage second = new PDPage(PDRectangle.A4);
            document.addPage(second);
            try (PDPageContentStream stream = new PDPageContentStream(document, second)) {
                text(stream, 14, true, 40, 760, "Work Experience");
                text(stream, 10, false, 40, 738,
                        "Example Technology Ltd  Java Backend Engineer  2025.01 - now");
                text(stream, 10, false, 55, 718, "- Developed order center backend services");
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }

    private static byte[] singleColumnPdf() throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                text(stream, 14, true, 60, 760, "Zhang San | Backend Engineer");
                text(stream, 14, true, 60, 720, "Education");
                text(stream, 11, false, 60, 700, "2019-2023  Zhejiang University  Bachelor");
                text(stream, 14, true, 60, 660, "Skills");
                text(stream, 11, false, 60, 640, "Java, Spring Boot, MySQL, Redis");
                text(stream, 14, true, 60, 600, "Project Experience");
                text(stream, 11, false, 60, 580, "Order Center | owner | 2025.03-2025.09");
                text(stream, 11, false, 80, 562, "- Designed the main order flow with idempotency");
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }

    private static byte[] twoColumnPdf() throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                text(stream, 12, false, 60, 780, "Zhang San  |  Backend Engineer  |  zhangsan@example.com");
                text(stream, 13, true, 60, 720, "Education");
                text(stream, 11, false, 60, 700, "2019-2023  Zhejiang University  Bachelor");
                text(stream, 13, true, 360, 720, "Skills");
                text(stream, 11, false, 360, 700, "Java, Spring Boot, MySQL, Redis");
                text(stream, 13, true, 60, 650, "Project Experience");
                text(stream, 11, false, 60, 630, "Order Center | owner | 2025.03-2025.09");
                text(stream, 11, false, 60, 612, "- Designed the main order flow with idempotency");
                text(stream, 13, true, 360, 650, "Certificates");
                text(stream, 11, false, 360, 630, "Oracle OCP, English CET-6");
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }

    private static byte[] docxWithHeadings() throws IOException {
        try (XWPFDocument document = new XWPFDocument()) {
            XWPFParagraph education = document.createParagraph();
            education.setStyle("Heading 1");
            education.createRun().setText("Education");
            XWPFParagraph educationBody = document.createParagraph();
            educationBody.createRun().setText("2019-2023  Zhejiang University  Computer Science  Bachelor");

            XWPFParagraph skills = document.createParagraph();
            skills.setStyle("Heading 1");
            skills.createRun().setText("Skills");
            XWPFParagraph skillsBody = document.createParagraph();
            skillsBody.createRun().setText("Java, Redis, MySQL");

            XWPFParagraph projects = document.createParagraph();
            projects.setStyle("Heading 1");
            projects.createRun().setText("Projects");
            XWPFParagraph projectBody = document.createParagraph();
            projectBody.createRun().setText("Order Center | owner | 2025.03-2025.09");
            XWPFParagraph duty = document.createParagraph();
            duty.createRun().setText("- Designed the main order flow with idempotency");

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.write(out);
            return out.toByteArray();
        }
    }

    private static void text(PDPageContentStream stream, int size, boolean bold, float x, float y, String value)
            throws IOException {
        stream.beginText();
        stream.setFont(new PDType1Font(bold
                ? Standard14Fonts.FontName.HELVETICA_BOLD
                : Standard14Fonts.FontName.HELVETICA), size);
        stream.newLineAtOffset(x, y);
        stream.showText(value);
        stream.endText();
    }

    /**
     * 避免未使用告警。
     */
    @SuppressWarnings("unused")
    private static List<DocumentBlock> unused() {
        return List.of();
    }
}
