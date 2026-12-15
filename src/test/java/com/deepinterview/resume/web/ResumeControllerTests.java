package com.deepinterview.resume.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = "app.storage.dir=target/test-uploads")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ResumeControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${app.resume.max-per-user}")
    private int maxPerUser;

    @Test
    void defaultResumeLimitIsTen() {
        assertThat(maxPerUser).isEqualTo(10);
    }

    @Test
    void uploadPdfCreatesDraftWithExtractedText() throws Exception {
        MockHttpSession session = registerAndLogin("resume-pdf@example.com");
        byte[] pdf = pdfBytes("Java Backend Engineer with 3 years experience building order platforms");

        MvcResult result = mockMvc.perform(multipart("/api/v1/resumes")
                        .file(new MockMultipartFile("file", "my-resume.pdf", "application/pdf", pdf))
                        .with(csrf())
                        .session(session))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.sourceType").value("PDF"))
                .andExpect(jsonPath("$.name").value("my-resume"))
                .andExpect(jsonPath("$.rawText").value(org.hamcrest.Matchers.containsString("Java Backend")))
                .andExpect(jsonPath("$.fileId").isNumber())
                .andExpect(jsonPath("$.editable").value(true))
                .andReturn();

        JsonNode body = readJson(result);
        assertThat(body.get("parseError").isNull()).isTrue();
    }

    @Test
    void uploadDocxCreatesDraft() throws Exception {
        MockHttpSession session = registerAndLogin("resume-docx@example.com");

        mockMvc.perform(multipart("/api/v1/resumes")
                        .file(new MockMultipartFile("file", "cv.docx", docxContentType(),
                                docxBytes("Order Center Refactor for high concurrency e-commerce")))
                        .with(csrf())
                        .session(session))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.sourceType").value("DOCX"))
                .andExpect(jsonPath("$.rawText").value(org.hamcrest.Matchers.containsString("Order Center")))
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void createFromText() throws Exception {
        MockHttpSession session = registerAndLogin("resume-text@example.com");

        mockMvc.perform(post("/api/v1/resumes/text")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"粘贴版本","text":"Java 后端工程师\\n熟悉 Spring Boot 与 MySQL"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.sourceType").value("TEXT"))
                .andExpect(jsonPath("$.name").value("粘贴版本"))
                .andExpect(jsonPath("$.fileId").isEmpty());
    }

    @Test
    void uploadAcceptsChineseNameAsFormField() throws Exception {
        MockHttpSession session = registerAndLogin("resume-chinese-name@example.com");
        byte[] pdf = pdfBytes("Java Backend Engineer with 3 years experience building order platforms");

        mockMvc.perform(multipart("/api/v1/resumes")
                        .file(new MockMultipartFile("file", "简历.pdf", "application/pdf", pdf))
                        .param("name", "双栏简历-2026 春招")
                        .with(csrf())
                        .session(session))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("双栏简历-2026 春招"))
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void detectedSectionsAreReturnedAndCanBePrefilled() throws Exception {
        MockHttpSession session = registerAndLogin("resume-sections@example.com");
        byte[] pdf = twoColumnPdfBytes();

        MvcResult upload = mockMvc.perform(multipart("/api/v1/resumes")
                        .file(new MockMultipartFile("file", "two-column.pdf", "application/pdf", pdf))
                        .with(csrf())
                        .session(session))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sections.length()").value(org.hamcrest.Matchers.greaterThan(2)))
                .andExpect(jsonPath("$.draft.skills[0]").value("Java"))
                .andReturn();

        long id = readJson(upload).get("id").asLong();
        JsonNode sections = readJson(upload).get("sections");
        int skillSectionIndex = -1;
        for (JsonNode section : sections) {
            if ("SKILL".equals(section.get("category").asText())) {
                skillSectionIndex = section.get("index").asInt();
            }
        }
        assertThat(skillSectionIndex).isGreaterThanOrEqualTo(0);

        String body = "{\"sectionIndex\":" + skillSectionIndex + "}";
        mockMvc.perform(post("/api/v1/resumes/" + id + "/prefill")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skills[0]").value("Java"));
    }
    @Test
    void rejectsUnsupportedExtensionAndFakedContent() throws Exception {
        MockHttpSession session = registerAndLogin("resume-invalid@example.com");

        mockMvc.perform(multipart("/api/v1/resumes")
                        .file(new MockMultipartFile("file", "resume.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8)))
                        .with(csrf())
                        .session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("仅支持 PDF 或 DOCX 格式的简历文件"));

        mockMvc.perform(multipart("/api/v1/resumes")
                        .file(new MockMultipartFile("file", "fake.pdf", "application/pdf",
                                "this is not a pdf".getBytes(StandardCharsets.UTF_8)))
                        .with(csrf())
                        .session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("文件内容不是有效的 PDF"));
    }

    @Test
    void scanLikePdfIsMarkedParseFailed() throws Exception {
        MockHttpSession session = registerAndLogin("resume-scan@example.com");

        mockMvc.perform(multipart("/api/v1/resumes")
                        .file(new MockMultipartFile("file", "scan.pdf", "application/pdf", emptyPdfBytes()))
                        .with(csrf())
                        .session(session))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PARSE_FAILED"))
                .andExpect(jsonPath("$.parseError").value(org.hamcrest.Matchers.containsString("扫描件")))
                .andExpect(jsonPath("$.editable").value(true));
    }

    @Test
    void editDraftThenConfirm() throws Exception {
        MockHttpSession session = registerAndLogin("resume-confirm@example.com");
        long id = createTextResume(session, "确认流程");

        mockMvc.perform(put("/api/v1/resumes/" + id + "/draft")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"确认流程-v2","content":{"schemaVersion":"resume.v1",
                                "summary":"3 年 Java 后端经验",
                                "skills":["Java","Spring Boot"],
                                "projects":[{"name":"订单中心","role":"负责人","duties":["负责主流程"],
                                "achievements":[{"metric":"P99 800ms→120ms","evidence":"原文片段"}]}],
                                "workExperiences":[],"educations":[],
                                "followupCandidates":[{"statement":"QPS 提升 3 倍","reason":"缺少压测口径"}]}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("确认流程-v2"))
                .andExpect(jsonPath("$.draft.skills[0]").value("Java"))
                .andExpect(jsonPath("$.draft.projects[0].achievements[0].metric")
                        .value("P99 800ms→120ms"))
                .andExpect(jsonPath("$.draft.followupCandidates[0].statement").value("QPS 提升 3 倍"));

        mockMvc.perform(post("/api/v1/resumes/" + id + "/confirm").with(csrf()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.confirmed.skills[0]").value("Java"))
                .andExpect(jsonPath("$.confirmedAt").isNotEmpty());

        // READY 版本仍可直接修改：保存后保持可用，draft 与 confirmed 同步更新
        mockMvc.perform(put("/api/v1/resumes/" + id + "/draft")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"确认流程-v3","content":{"skills":["Go","Redis"]}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("确认流程-v3"))
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.editable").value(true))
                .andExpect(jsonPath("$.draft.skills[0]").value("Go"))
                .andExpect(jsonPath("$.confirmed.skills[0]").value("Go"))
                .andExpect(jsonPath("$.confirmed.skills[1]").value("Redis"));

        // 修改已有版本不会新建副本
        mockMvc.perform(get("/api/v1/resumes").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].editable").value(true));

        mockMvc.perform(get("/api/v1/resumes/" + id).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.draft.skills[0]").value("Go"))
                .andExpect(jsonPath("$.confirmed.skills[0]").value("Go"));

        // content 为空表示只改名，不清空已有内容
        mockMvc.perform(put("/api/v1/resumes/" + id + "/draft")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"确认流程-v4\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("确认流程-v4"))
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.confirmed.skills[0]").value("Go"));
    }

    @Test
    void confirmWithoutContentIsRejected() throws Exception {
        MockHttpSession session = registerAndLogin("resume-empty@example.com");
        long id = createTextResume(session, "空内容");

        mockMvc.perform(post("/api/v1/resumes/" + id + "/confirm").with(csrf()).session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("请先填写简历内容")));
    }

    @Test
    void createVersionFromReadyResume() throws Exception {
        MockHttpSession session = registerAndLogin("resume-version@example.com");
        long id = createTextResume(session, "原版本");
        mockMvc.perform(put("/api/v1/resumes/" + id + "/draft")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":{\"skills\":[\"Java\"]}}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/resumes/" + id + "/confirm").with(csrf()).session(session))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/resumes/" + id + "/versions")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"原版本-修订\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.name").value("原版本-修订"))
                .andExpect(jsonPath("$.parentId").value(id))
                .andExpect(jsonPath("$.draft.skills[0]").value("Java"));
    }

    @Test
    void listOnlyContainsOwnResumes() throws Exception {
        MockHttpSession first = registerAndLogin("resume-list-a@example.com");
        createTextResume(first, "A 的简历");

        MockHttpSession second = registerAndLogin("resume-list-b@example.com");
        createTextResume(second, "B 的简历");

        MvcResult result = mockMvc.perform(get("/api/v1/resumes").session(second))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("B 的简历"))
                .andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("A 的简历");
    }

    @Test
    void cannotAccessOtherUsersResume() throws Exception {
        MockHttpSession owner = registerAndLogin("resume-owner@example.com");
        long id = createTextResume(owner, "私有简历");

        MockHttpSession other = registerAndLogin("resume-stranger@example.com");
        mockMvc.perform(get("/api/v1/resumes/" + id).session(other)).andExpect(status().isNotFound());
        mockMvc.perform(put("/api/v1/resumes/" + id + "/draft")
                        .with(csrf())
                        .session(other)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":{\"skills\":[\"Hack\"]}}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/resumes/" + id + "/confirm").with(csrf()).session(other))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/resumes/" + id).with(csrf()).session(other))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteRemovesResumeAndFile() throws Exception {
        MockHttpSession session = registerAndLogin("resume-delete@example.com");
        byte[] pdf = pdfBytes("Java Backend Engineer with 3 years experience building order platforms");

        MvcResult upload = mockMvc.perform(multipart("/api/v1/resumes")
                        .file(new MockMultipartFile("file", "delete-me.pdf", "application/pdf", pdf))
                        .with(csrf())
                        .session(session))
                .andExpect(status().isCreated())
                .andReturn();
        long id = readJson(upload).get("id").asLong();
        long fileId = readJson(upload).get("fileId").asLong();

        mockMvc.perform(get("/api/v1/files/" + fileId).session(session))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));

        mockMvc.perform(delete("/api/v1/resumes/" + id).with(csrf()).session(session))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/resumes/" + id).session(session)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/files/" + fileId).session(session)).andExpect(status().isNotFound());
    }

    @Test
    void cannotReadOtherUsersFile() throws Exception {
        MockHttpSession owner = registerAndLogin("file-owner@example.com");
        MvcResult upload = mockMvc.perform(multipart("/api/v1/resumes")
                        .file(new MockMultipartFile("file", "private.pdf", "application/pdf",
                                pdfBytes("Java Backend Engineer with 3 years experience building order platforms")))
                        .with(csrf())
                        .session(owner))
                .andExpect(status().isCreated())
                .andReturn();
        long fileId = readJson(upload).get("fileId").asLong();

        MockHttpSession other = registerAndLogin("file-stranger@example.com");
        mockMvc.perform(get("/api/v1/files/" + fileId).session(other)).andExpect(status().isNotFound());
    }

    @Test
    void requiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/resumes")).andExpect(status().isUnauthorized());
        mockMvc.perform(multipart("/api/v1/resumes")
                        .file(new MockMultipartFile("file", "a.pdf", "application/pdf",
                                pdfBytes("Java Backend Engineer with 3 years experience building order platforms")))
                        .with(csrf()))
                .andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- helpers

    private long createTextResume(MockHttpSession session, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/resumes/text")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"text\":\"简历正文内容，用于测试流程\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asLong();
    }

    private MockHttpSession registerAndLogin(String email) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated());
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("email", email)
                        .param("password", "password123"))
                .andExpect(status().isNoContent())
                .andReturn();
        return (MockHttpSession) login.getRequest().getSession(false);
    }

    private JsonNode readJson(MvcResult result) throws IOException {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private static String docxContentType() {
        return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    }

    private static byte[] pdfBytes(String text) throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                stream.newLineAtOffset(50, 700);
                stream.showText(text);
                stream.endText();
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }

    private static byte[] emptyPdfBytes() throws IOException {
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage(PDRectangle.A4));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }

    private static byte[] docxBytes(String text) throws IOException {
        try (XWPFDocument document = new XWPFDocument()) {
            XWPFParagraph paragraph = document.createParagraph();
            paragraph.createRun().setText(text);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.write(out);
            return out.toByteArray();
        }
    }

    /**
     * 双栏简历：左栏教育背景与项目经历，右栏技能与证书。
     */
    private static byte[] twoColumnPdfBytes() throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                text(stream, 13, true, 60, 720, "Education");
                text(stream, 11, false, 60, 700, "2019-2023  Zhejiang University  Bachelor");
                text(stream, 13, true, 360, 720, "Skills");
                text(stream, 11, false, 360, 700, "Java, Spring Boot, MySQL, Redis");
                text(stream, 13, true, 60, 650, "Project Experience");
                text(stream, 11, false, 60, 630, "Order Center | owner | 2025.03-2025.09");
                text(stream, 13, true, 360, 650, "Certificates");
                text(stream, 11, false, 360, 630, "Oracle OCP, English CET-6");
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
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
}
