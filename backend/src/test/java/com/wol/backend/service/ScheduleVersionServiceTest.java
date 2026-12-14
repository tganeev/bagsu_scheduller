package com.wol.backend.service;

import com.wol.backend.dto.ScheduleVersionResponse;
import com.wol.backend.entity.ScheduleStatus;
import com.wol.backend.entity.ScheduleVersion;
import com.wol.backend.repository.ScheduleVersionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class ScheduleVersionServiceTest {

    @Autowired
    private ScheduleVersionService service;
    @Autowired
    private ScheduleVersionRepository repository;

    @Test
    void returnsCompactNamePeriodAndSavedReport() {
        ScheduleVersion version = version(7, LocalDate.of(2026, 2, 2), LocalDate.of(2026, 2, 8));
        version.setName("Версия 7 от 14.12.2026 15:06");
        version.setGenerationReport("{\"generatedCount\":3,\"message\":\"Готово\"}");
        version = repository.save(version);
        java.util.UUID versionId = version.getId();

        ScheduleVersionResponse response = service.listVersions().stream()
                .filter(item -> item.id().equals(versionId))
                .findFirst()
                .orElseThrow();

        assertThat(response.name()).isEqualTo("Версия 7");
        assertThat(response.versionNumber()).isEqualTo(7);
        assertThat(response.periodStart()).isEqualTo(LocalDate.of(2026, 2, 2));
        assertThat(response.periodEnd()).isEqualTo(LocalDate.of(2026, 2, 8));
        assertThat(response.hasReport()).isTrue();
        assertThat(service.getReport(versionId).get("generatedCount").asInt()).isEqualTo(3);
    }

    @Test
    void computesNextVersionNumberWithinPeriod() {
        LocalDate start = LocalDate.of(2026, 3, 2);
        LocalDate end = LocalDate.of(2026, 3, 8);
        repository.save(version(2, start, end));
        repository.save(version(5, start, end));

        assertThat(repository.maxVersionNumberForPeriod(start, end)).isEqualTo(5);
        assertThat(repository.maxVersionNumberForPeriod(start.plusWeeks(1), end.plusWeeks(1))).isZero();
    }

    @Test
    void deletesVersionWithoutEntries() {
        ScheduleVersion version = repository.save(version(1, LocalDate.of(2026, 4, 6), LocalDate.of(2026, 4, 12)));

        service.deleteVersion(version.getId());

        assertThat(repository.findById(version.getId())).isEmpty();
    }

    private ScheduleVersion version(int number, LocalDate start, LocalDate end) {
        ScheduleVersion version = new ScheduleVersion();
        version.setVersionNumber(number);
        version.setPeriodStart(start);
        version.setPeriodEnd(end);
        version.setName("Версия " + number);
        version.setStatus(ScheduleStatus.DRAFT);
        return version;
    }
}
