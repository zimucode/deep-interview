package com.deepinterview.interview.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.deepinterview.interview.domain.PaceAction;
import org.junit.jupiter.api.Test;

class PaceControllerTests {

    private PaceController.Input input(boolean severe, boolean evidence, String action, String direction,
                                       boolean directionValid, boolean allow, int count, int max,
                                       boolean dontKnow, boolean offTopic) {
        return new PaceController.Input(severe, evidence, action, direction, directionValid,
                allow, count, max, dontKnow, offTopic);
    }

    @Test
    void followUpRequiresModelSuggestionValidDirectionAndBudget() {
        assertThat(PaceController.decide(input(false, false, "FOLLOW_UP", "方向A", true, true, 0, 3, false, false))
                .action()).isEqualTo(PaceAction.FOLLOW_UP);
        assertThat(PaceController.decide(input(false, false, "FOLLOW_UP", "乱方向", false, true, 0, 3, false, false))
                .action()).isEqualTo(PaceAction.NEXT);
        assertThat(PaceController.decide(input(false, false, "FOLLOW_UP", "方向A", true, true, 3, 3, false, false))
                .action()).isEqualTo(PaceAction.NEXT);
        assertThat(PaceController.decide(input(false, false, "NEXT", "NONE", false, true, 0, 3, false, false))
                .action()).isEqualTo(PaceAction.NEXT);
    }

    @Test
    void dontKnowAndOffTopicDoNotFollowUp() {
        assertThat(PaceController.decide(input(false, false, "FOLLOW_UP", "方向A", true, true, 0, 3, true, false))
                .action()).isEqualTo(PaceAction.NEXT);
        assertThat(PaceController.decide(input(false, false, "FOLLOW_UP", "方向A", true, true, 0, 3, false, true))
                .action()).isEqualTo(PaceAction.NEXT);
    }

    @Test
    void onlySevereConductWithEvidenceCanEnd() {
        assertThat(PaceController.decide(input(true, true, "END", "NONE", false, true, 0, 3, false, false))
                .action()).isEqualTo(PaceAction.END);
        assertThat(PaceController.decide(input(true, false, "END", "NONE", false, true, 0, 3, false, false))
                .action()).isEqualTo(PaceAction.NEXT);
        assertThat(PaceController.decide(input(false, false, "END", "NONE", false, true, 0, 3, false, false))
                .action()).isEqualTo(PaceAction.NEXT);
    }
}
