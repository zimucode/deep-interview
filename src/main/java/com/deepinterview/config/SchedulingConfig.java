package com.deepinterview.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 定时任务开关：报告任务的补偿扫描依赖 Spring Scheduling。
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
