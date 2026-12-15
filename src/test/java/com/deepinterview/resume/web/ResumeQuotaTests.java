package com.deepinterview.resume.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

/**
 * 普通用户简历数量上限：文本、上传、复制三条创建路径统一受限；删除后可恢复名额。
 * 这里把上限调小为 3，便于验证。
 */
@SpringBootTest(properties = {
        "app.ai.mode=mock",
        "app.storage.dir=target/test-uploads",
        "app.resume.max-per-user=3"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ResumeQuotaTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void textCreationStopsAtLimitAndDeletingFreesASlot() throws Exception {
        MockHttpSession session = registerAndLogin("quota-text@example.com");
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            ids.add(createText(session, "配额版本-" + i));
        }

        mockMvc.perform(get("/api/v1/resumes/quota").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.used").value(3))
                .andExpect(jsonPath("$.limit").value(3));

        mockMvc.perform(textRequest(session, "超额版本"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        org.hamcrest.Matchers.containsString("已达上限")))
                .andExpect(jsonPath("$.limit").value(3));

        mockMvc.perform(get("/api/v1/resumes").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        mockMvc.perform(delete("/api/v1/resumes/" + ids.get(0)).with(csrf()).session(session))
                .andExpect(status().isNoContent());
        createText(session, "删除后新建");

        mockMvc.perform(get("/api/v1/resumes/quota").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.used").value(3));

        // 配额按用户隔离：其他用户不受影响
        MockHttpSession other = registerAndLogin("quota-other@example.com");
        createText(other, "另一个用户的简历");
        mockMvc.perform(get("/api/v1/resumes/quota").session(other))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.used").value(1))
                .andExpect(jsonPath("$.limit").value(3));
    }

    @Test
    void uploadAndCopyAlsoRespectLimit() throws Exception {
        MockHttpSession session = registerAndLogin("quota-upload@example.com");
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            ids.add(createText(session, "配额版本-" + i));
        }

        mockMvc.perform(multipart("/api/v1/resumes")
                        .file(new MockMultipartFile("file", "full.pdf", "application/pdf",
                                pdfBytes("Java Backend Engineer with 3 years experience")))
                        .with(csrf())
                        .session(session))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        org.hamcrest.Matchers.containsString("已达上限")));

        mockMvc.perform(post("/api/v1/resumes/" + ids.get(0) + "/versions")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"超出上限的副本\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        org.hamcrest.Matchers.containsString("已达上限")));

        mockMvc.perform(get("/api/v1/resumes/quota").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.used").value(3));
    }

    @Test
    void editingReadyResumeDoesNotCreateAVersionOrConsumeQuota() throws Exception {
        MockHttpSession session = registerAndLogin("quota-edit@example.com");
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            ids.add(createText(session, "配额版本-" + i));
        }
        long first = ids.get(0);

        mockMvc.perform(put("/api/v1/resumes/" + first + "/draft")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":{\"skills\":[\"Java\"]}}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/resumes/" + first + "/confirm")
                        .with(csrf()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"));

        mockMvc.perform(put("/api/v1/resumes/" + first + "/draft")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":{\"skills\":[\"Go\"]}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.confirmed.skills[0]").value("Go"));

        mockMvc.perform(get("/api/v1/resumes/quota").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.used").value(3));
    }

    // ---------------------------------------------------------------- helpers

    private org.springframework.test.web.servlet.RequestBuilder textRequest(MockHttpSession session, String name)
            throws Exception {
        return post("/api/v1/resumes/text")
                .with(csrf())
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + name + "\",\"text\":\"简历正文内容，用于测试配额\"}");
    }

    private long createText(MockHttpSession session, String name) throws Exception {
        MvcResult result = mockMvc.perform(textRequest(session, name))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .get("id").asLong();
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
}
