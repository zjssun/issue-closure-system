package issue_rectification_server.issue;

import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IssueNumberServiceTest {
    @Mock private IssueNumberSequenceMapper sequences;

    @Test
    void nextLocksAndIncrementsTheBusinessDateSequence() {
        LocalDate date = LocalDate.of(2026, 8, 17);
        when(sequences.lockCurrentValue(date)).thenReturn(41L);
        when(sequences.updateValue(date, 42L)).thenReturn(1);

        String issueNo = new IssueNumberService(sequences).next(date);

        assertThat(issueNo).isEqualTo("ISS-20260817-0042");
        verify(sequences).ensureDate(date);
        verify(sequences).lockCurrentValue(date);
        verify(sequences).updateValue(date, 42L);
    }

    @Test
    void sequenceContinuesBeyondFourDigitsWithoutTruncation() {
        LocalDate date = LocalDate.of(2026, 8, 17);
        when(sequences.lockCurrentValue(date)).thenReturn(9999L);
        when(sequences.updateValue(date, 10000L)).thenReturn(1);

        assertThat(new IssueNumberService(sequences).next(date)).isEqualTo("ISS-20260817-10000");
    }

    @Test
    void failedAtomicUpdateReturnsStableBusinessError() {
        LocalDate date = LocalDate.of(2026, 8, 17);
        when(sequences.lockCurrentValue(date)).thenReturn(3L);
        when(sequences.updateValue(date, 4L)).thenReturn(0);

        assertThatThrownBy(() -> new IssueNumberService(sequences).next(date))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).code())
            .isEqualTo(ErrorCode.ISSUE_NUMBER_GENERATION_FAILED);
    }
}