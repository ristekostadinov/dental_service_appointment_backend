package riste.kostadinov.graduation.project.configuration;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;

@Configuration
@ConfigurationProperties(prefix = "appointments")
@Getter
@Setter
public class AppointmentProperties {
    /** The clinics' local time. Slots and opening hours are in this zone. */
    private ZoneId timeZone = ZoneId.of("Europe/Skopje");
    private LocalTime firstSlot = LocalTime.of(9, 0);
    /** The last time a patient can book. */
    private LocalTime lastSlot = LocalTime.of(20, 0);
    /** Patients can cancel online until this long before the start. */
    private Duration cancelNotice = Duration.ofHours(2);

    /** The current time as a bean, so that tests can choose it. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
