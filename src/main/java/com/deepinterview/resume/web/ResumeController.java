package com.deepinterview.resume.web;

import com.deepinterview.resume.domain.ResumeContent;
import com.deepinterview.resume.service.ResumeService;
import com.deepinterview.user.security.AppUserDetails;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/resumes")
public class ResumeController {

    private final ResumeService resumeService;

    public ResumeController(ResumeService resumeService) {
        this.resumeService = resumeService;
    }

    /**
     * 当前用户的简历版本列表。
     */
    @GetMapping
    public List<ResumeSummaryResponse> list(@AuthenticationPrincipal AppUserDetails principal) {
        return resumeService.list(principal.userId());
    }

    /**
     * 当前用户的简历数量配额（已用 / 上限）。
     */
    @GetMapping("/quota")
    public ResumeQuotaResponse quota(@AuthenticationPrincipal AppUserDetails principal) {
        return resumeService.quota(principal.userId());
    }

    /**
     * 上传简历文件（PDF / DOCX）。
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ResumeDetailResponse upload(
            @AuthenticationPrincipal AppUserDetails principal,
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "name", required = false) String name) {
        return resumeService.uploadFile(principal.userId(), file, name);
    }

    /**
     * 用粘贴的文本创建简历版本。
     */
    @PostMapping(path = "/text", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ResumeDetailResponse createFromText(
            @AuthenticationPrincipal AppUserDetails principal,
            @Valid @RequestBody TextResumeRequest request) {
        return resumeService.createFromText(principal.userId(), request.text(), request.name());
    }

    /**
     * 简历版本详情。
     */
    @GetMapping("/{id}")
    public ResumeDetailResponse get(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable("id") Long id) {
        return resumeService.get(principal.userId(), id);
    }

    /**
     * 保存修改（名称 + 结构化内容）。READY 版本也可以直接修改并保持可用。
     */
    @PutMapping("/{id}/draft")
    public ResumeDetailResponse updateDraft(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable("id") Long id,
            @Valid @RequestBody DraftResumeRequest request) {
        return resumeService.updateDraft(principal.userId(), id, request.name(), request.content());
    }

    /**
     * 将未确认的版本确认保存为可用版本。
     */
    @PostMapping("/{id}/confirm")
    public ResumeDetailResponse confirm(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable("id") Long id) {
        return resumeService.confirm(principal.userId(), id);
    }

    /**
     * 基于已有版本复制新版本（同样受每用户简历数量上限约束）。
     */
    @PostMapping(path = "/{id}/versions", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ResumeDetailResponse createVersion(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable("id") Long id,
            @Valid @RequestBody CreateVersionRequest request) {
        return resumeService.createVersion(principal.userId(), id, request.name());
    }

    /**
     * 对某个章节重新生成预填内容。
     */
    @PostMapping(path = "/{id}/prefill", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResumeContent prefillSection(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable("id") Long id,
            @Valid @RequestBody PrefillRequest request) {
        return resumeService.prefillSection(principal.userId(), id, request.sectionIndex());
    }

    /**
     * 触发 AI 解析（异步）。前端轮询简历详情查看结果；READY 版本解析后回到 DRAFT。
     */
    @PostMapping("/{id}/parse")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ResumeDetailResponse parse(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable("id") Long id) {
        return resumeService.startParse(principal.userId(), id);
    }

    /**
     * 删除简历版本。
     */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable("id") Long id) {
        resumeService.delete(principal.userId(), id);
    }

    /**
     * 粘贴文本创建简历的请求体。
     */
    public record TextResumeRequest(
            @NotBlank(message = "简历内容不能为空") String text,
            @Size(max = 100, message = "简历名称不能超过 100 个字符") String name) {
    }

    /**
     * 修改草稿的请求体。
     */
    public record DraftResumeRequest(
            @Size(max = 100, message = "简历名称不能超过 100 个字符") String name,
            ResumeContent content) {
    }

    /**
     * 创建新版本的请求体。
     */
    public record CreateVersionRequest(
            @Size(max = 100, message = "简历名称不能超过 100 个字符") String name) {
    }

    /**
     * 章节预填请求。
     */
    public record PrefillRequest(int sectionIndex) {
    }
}
