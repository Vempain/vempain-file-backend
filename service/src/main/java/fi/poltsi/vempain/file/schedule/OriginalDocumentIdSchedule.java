package fi.poltsi.vempain.file.schedule;

import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import fi.poltsi.vempain.file.service.OriginalDocumentIdService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class OriginalDocumentIdSchedule {

    private final OriginalDocumentIdService originalDocumentIdService;
    private final AtomicBoolean running = new AtomicBoolean();

    @Value("${vempain.original-document-id.enabled:true}")
    private boolean schedulerEnabled = true;

    @Value("${vempain.scheduling.enabled:true}")
    private boolean schedulingEnabled = true;

    @Scheduled(cron = "${vempain.original-document-id.cron:0 15 * * * *}")
    public void verifyDocumentIdsScheduled() {
        if (!schedulerEnabled
            || !schedulingEnabled
            || !running.compareAndSet(false, true)) {
            return;
        }

        try {
            originalDocumentIdService.verifyAllRegisteredFiles();
        } catch (Exception e) {
            log.error("Original document ID verification run failed", e);
        } finally {
            running.set(false);
        }
    }
}
