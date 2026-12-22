package com.deepinterview.report.web;

import com.deepinterview.report.service.ReportService;
import com.deepinterview.user.security.AppUserDetails;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 报告分析接口。
 */
@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    /**
     * 历史报告列表：本人所有已结束的面试及报告状态。
     */
    @GetMapping
    public List<ReportDtos.SummaryResponse> list(@AuthenticationPrincipal AppUserDetails principal) {
        return reportService.list(principal.userId());
    }

    /**
     * 报告详情（按面试会话 id）。
     */
    @GetMapping("/{sessionId}")
    public ReportDtos.DetailResponse get(@AuthenticationPrincipal AppUserDetails principal,
                                          @PathVariable("sessionId") Long sessionId) {
        return reportService.get(principal.userId(), sessionId);
    }

    /**
     * 报告生成失败后手动重试。
     */
    @PostMapping("/{sessionId}/retry")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ReportDtos.DetailResponse retry(@AuthenticationPrincipal AppUserDetails principal,
                                           @PathVariable("sessionId") Long sessionId) {
        return reportService.retry(principal.userId(), sessionId);
    }
}
