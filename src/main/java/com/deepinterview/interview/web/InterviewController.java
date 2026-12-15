package com.deepinterview.interview.web;

import com.deepinterview.interview.service.InterviewService;
import com.deepinterview.user.security.AppUserDetails;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/v1/interviews")
public class InterviewController {

    private final InterviewService interviewService;
    private final ObjectMapper objectMapper;

    public InterviewController(InterviewService interviewService, ObjectMapper objectMapper) {
        this.interviewService = interviewService;
        this.objectMapper = objectMapper;
    }

    @GetMapping
    public List<InterviewDtos.SummaryResponse> list(@AuthenticationPrincipal AppUserDetails principal) {
        return interviewService.list(principal.userId());
    }

    @GetMapping("/options")
    public InterviewDtos.OptionsResponse options() {
        return interviewService.options();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public InterviewDtos.DetailResponse create(
            @AuthenticationPrincipal AppUserDetails principal,
            @RequestBody InterviewDtos.CreateRequest request) {
        return interviewService.create(principal.userId(), request);
    }

    @GetMapping("/{id}")
    public InterviewDtos.DetailResponse get(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable("id") Long id) {
        return interviewService.get(principal.userId(), id);
    }

    @PostMapping("/{id}/plan")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public InterviewDtos.DetailResponse retryPlan(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable("id") Long id) {
        return interviewService.retryPlan(principal.userId(), id);
    }

    @PostMapping("/{id}/start")
    public InterviewDtos.DetailResponse start(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable("id") Long id) {
        return interviewService.start(principal.userId(), id);
    }

    /**
     * 提交回答。流程内校验失败时返回普通 JSON ProblemDetail；进入流式后返回
     * text/event-stream（message / state / done / error）。
     */
    @PostMapping(value = "/{id}/turns", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public void submitAnswer(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable("id") Long id,
            @RequestBody InterviewDtos.TurnRequest request,
            HttpServletResponse response) throws IOException {
        try {
            response.setCharacterEncoding("UTF-8");
            response.setContentType(MediaType.TEXT_EVENT_STREAM_VALUE);
            response.setHeader("Cache-Control", "no-cache");
            response.setHeader("X-Accel-Buffering", "no");
            PrintWriter writer = response.getWriter();
            interviewService.submitAnswer(principal.userId(), id,
                    request == null ? null : request.clientMessageId(),
                    request == null ? null : request.content(),
                    (event, data) -> writeEvent(writer, event, data));
        } catch (RuntimeException e) {
            if (!response.isCommitted()) {
                response.reset();
            }
            throw e;
        }
    }

    @PostMapping("/{id}/hint")
    public InterviewDtos.DetailResponse hint(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable("id") Long id) {
        return interviewService.hint(principal.userId(), id);
    }

    @PostMapping("/{id}/skip")
    public InterviewDtos.DetailResponse skip(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable("id") Long id) {
        return interviewService.skip(principal.userId(), id);
    }

    @PostMapping("/{id}/finish")
    public InterviewDtos.DetailResponse finish(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable("id") Long id) {
        return interviewService.finish(principal.userId(), id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable("id") Long id) {
        interviewService.delete(principal.userId(), id);
    }

    private void writeEvent(PrintWriter writer, String event, Object data) {
        try {
            writer.write("event:" + event + "\n");
            writer.write("data:" + objectMapper.writeValueAsString(data) + "\n\n");
            writer.flush();
        } catch (RuntimeException e) {
            // 客户端断开不能中断业务落库；让后端继续完成本轮。
        }
    }
}
