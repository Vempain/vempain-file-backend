package fi.poltsi.vempain.file.schedule;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import fi.poltsi.vempain.file.service.OriginalDocumentIdService;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class OriginalDocumentIdScheduleUTC {

    @Mock
    private OriginalDocumentIdService originalDocumentIdService;
    @InjectMocks
    private OriginalDocumentIdSchedule schedule;

    @Test
    void doesNotRunWhenSchedulingIsDisabled() {
        ReflectionTestUtils.setField(schedule, "schedulingEnabled", false);

        schedule.verifyDocumentIdsScheduled();

        verifyNoInteractions(originalDocumentIdService);
    }

    @Test
    void checksRegisteredFilesWhenEnabled() {
        schedule.verifyDocumentIdsScheduled();

        verify(originalDocumentIdService).verifyAllRegisteredFiles();
    }
}
