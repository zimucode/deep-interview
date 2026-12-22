-- V9：面试与知识树绑定。
--
-- interview_session.skill_tree_id：本场面试使用的知识树（创建时校验 ACTIVE 且本人可见）。
-- interview_plan_item.knowledge_node_id：主问题绑定的知识点（主问题与追问共用）。
-- 外键 ON DELETE SET NULL：删除知识树不删面试历史，仅解除绑定。

ALTER TABLE `interview_session`
    ADD COLUMN `skill_tree_id` BIGINT UNSIGNED NULL COMMENT '本场面试使用的知识树' AFTER `resume_id`,
    ADD CONSTRAINT `fk_interview_session_skill_tree` FOREIGN KEY (`skill_tree_id`)
        REFERENCES `skill_tree` (`id`) ON DELETE SET NULL;

ALTER TABLE `interview_plan_item`
    ADD COLUMN `knowledge_node_id` BIGINT UNSIGNED NULL COMMENT '主问题绑定的知识点' AFTER `knowledge_point`,
    ADD CONSTRAINT `fk_interview_plan_item_knowledge_node` FOREIGN KEY (`knowledge_node_id`)
        REFERENCES `knowledge_node` (`id`) ON DELETE SET NULL;
