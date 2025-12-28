package org.lia.service.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class TwoPhaseCommitSweeper {

    private static final Logger logger = LoggerFactory.getLogger(TwoPhaseCommitSweeper.class);
    private final TwoPhaseCommitService twoPhaseCommitService;

    public TwoPhaseCommitSweeper(TwoPhaseCommitService twoPhaseCommitService) {
        this.twoPhaseCommitService = twoPhaseCommitService;
    }

    @Scheduled(fixedDelay = 60000)
    public void sweepCompletedTransactions() {
        try {
            int removed = twoPhaseCommitService.cleanupCompleted();
            if (removed > 0) {
                logger.info("TwoPhaseCommitSweeper removed {} completed transactions", removed);
            }
        } catch (Exception e) {
            logger.error("TwoPhaseCommitSweeper error while cleaning completed transactions", e);
        }
    }
}

