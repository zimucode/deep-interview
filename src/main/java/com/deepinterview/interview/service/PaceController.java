package com.deepinterview.interview.service;

import com.deepinterview.interview.domain.PaceAction;

/**
 * 追问/换题的纯 Java 控制器。
 *
 * <p>是否合格、是否继续追问由评估模型的评分与建议决定；本控制器只执行硬约束：
 * 追问次数上限、方向池合法性、极端素养提前结束、以及 user signals 的强制换题。
 */
public final class PaceController {

    private PaceController() {
    }

    public record Input(
            boolean severeConduct,
            boolean validConductEvidence,
            String suggestedAction,
            String suggestedDirection,
            boolean directionValid,
            boolean allowFollowUp,
            int followUpCount,
            int maxFollowUp,
            boolean dontKnow,
            boolean offTopic) {
    }

    public record Decision(PaceAction action, String reason) {
    }

    public static Decision decide(Input in) {
        if (in.severeConduct()) {
            if (in.validConductEvidence()) {
                return new Decision(PaceAction.END, "CONDUCT");
            }
            return new Decision(PaceAction.NEXT, "CONDUCT_WITHOUT_VALID_EVIDENCE");
        }
        if (in.dontKnow() || in.offTopic()) {
            return new Decision(PaceAction.NEXT, "USER_SIGNAL");
        }
        if (!in.allowFollowUp()) {
            return new Decision(PaceAction.NEXT, "FOLLOW_UP_DISABLED");
        }
        if (in.followUpCount() >= in.maxFollowUp()) {
            return new Decision(PaceAction.NEXT, "FOLLOW_UP_LIMIT");
        }
        String action = in.suggestedAction() == null ? "" : in.suggestedAction().trim().toUpperCase();
        if ("FOLLOW_UP".equals(action) && in.directionValid()) {
            return new Decision(PaceAction.FOLLOW_UP, "MODEL_SUGGESTED");
        }
        return new Decision(PaceAction.NEXT, "MODEL_NEXT_OR_INVALID");
    }
}
