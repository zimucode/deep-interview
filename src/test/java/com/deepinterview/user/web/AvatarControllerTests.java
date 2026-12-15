package com.deepinterview.user.web;

import com.jayway.jsonpath.JsonPath;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.storage.dir=target/test-uploads")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AvatarControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void uploadReadReplaceAndDeleteAvatar() throws Exception {
        MockHttpSession session = registerAndLogin("avatar-flow@example.com", "password123");
        byte[] png = pngBytes(3, 2);

        MvcResult firstUpload = mockMvc.perform(multipart("/api/v1/me/avatar")
                        .file(new MockMultipartFile("file", "avatar.png", "image/png", png))
                        .with(csrf())
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usingCustomAvatar").value(true))
                .andExpect(jsonPath("$.avatarUrl").isNotEmpty())
                .andReturn();
        String firstUrl = readAvatarUrl(firstUpload);

        mockMvc.perform(get(firstUrl).session(session))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", MediaType.IMAGE_PNG_VALUE))
                .andExpect(content().bytes(png));

        MvcResult secondUpload = mockMvc.perform(multipart("/api/v1/me/avatar")
                        .file(new MockMultipartFile("file", "avatar.png", "image/png", pngBytes(4, 4)))
                        .with(csrf())
                        .session(session))
                .andExpect(status().isOk())
                .andReturn();
        String secondUrl = readAvatarUrl(secondUpload);
        assertThat(secondUrl).isNotEqualTo(firstUrl);

        // 旧头像地址不应再可访问
        mockMvc.perform(get(firstUrl).session(session)).andExpect(status().isNotFound());
        mockMvc.perform(get(secondUrl).session(session)).andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/me/avatar").with(csrf()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usingCustomAvatar").value(false))
                .andExpect(jsonPath("$.avatarUrl").isEmpty());
        mockMvc.perform(get(secondUrl).session(session)).andExpect(status().isNotFound());
    }

    @Test
    void rejectsUnsupportedOrFakeImage() throws Exception {
        MockHttpSession session = registerAndLogin("avatar-invalid@example.com", "password123");

        mockMvc.perform(multipart("/api/v1/me/avatar")
                        .file(new MockMultipartFile("file", "avatar.png", "image/png", "not-a-png".getBytes(StandardCharsets.UTF_8)))
                        .with(csrf())
                        .session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("仅支持 PNG、JPG、WebP 格式的图片"));

        mockMvc.perform(multipart("/api/v1/me/avatar")
                        .file(new MockMultipartFile("file", "avatar.svg", "image/svg+xml",
                                "<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>".getBytes(StandardCharsets.UTF_8)))
                        .with(csrf())
                        .session(session))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsOversizedAvatar() throws Exception {
        MockHttpSession session = registerAndLogin("avatar-large@example.com", "password123");
        byte[] tooLarge = new byte[(int) (2 * 1024 * 1024 + 1)];

        mockMvc.perform(multipart("/api/v1/me/avatar")
                        .file(new MockMultipartFile("file", "big.png", "image/png", tooLarge))
                        .with(csrf())
                        .session(session))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.detail").value("头像大小不能超过 2MB"));
    }

    @Test
    void cannotReadOtherUsersAvatar() throws Exception {
        MockHttpSession owner = registerAndLogin("avatar-owner@example.com", "password123");
        MvcResult upload = mockMvc.perform(multipart("/api/v1/me/avatar")
                        .file(new MockMultipartFile("file", "avatar.png", "image/png", pngBytes(2, 2)))
                        .with(csrf())
                        .session(owner))
                .andExpect(status().isOk())
                .andReturn();
        String avatarUrl = readAvatarUrl(upload);

        MockHttpSession other = registerAndLogin("avatar-other@example.com", "password123");
        mockMvc.perform(get(avatarUrl).session(other)).andExpect(status().isNotFound());
    }

    @Test
    void uploadRequiresAuthentication() throws Exception {
        mockMvc.perform(multipart("/api/v1/me/avatar")
                        .file(new MockMultipartFile("file", "avatar.png", "image/png", pngBytes(2, 2)))
                        .with(csrf()))
                .andExpect(status().isUnauthorized());
    }

    private MockHttpSession registerAndLogin(String email, String password) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isCreated());
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("email", email)
                        .param("password", password))
                .andExpect(status().isNoContent())
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        assertThat(session).isNotNull();
        return session;
    }

    private static String readAvatarUrl(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(body, "$.avatarUrl");
    }

    private static byte[] pngBytes(int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, 0xFF3366);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }
}
