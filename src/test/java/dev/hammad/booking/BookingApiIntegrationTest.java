package dev.hammad.booking;

import com.jayway.jsonpath.JsonPath;
import dev.hammad.booking.appointment.AppointmentDtos;
import dev.hammad.booking.appointment.AppointmentService;
import dev.hammad.booking.auth.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class BookingApiIntegrationTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    private static final long DENTIST = 1L;        // seeded by V2 migration, works 09:00-17:00
    private static final long CONSULTATION = 1L;   // 30 minutes

    @Autowired MockMvc mvc;
    @Autowired AppointmentService appointmentService;
    @Autowired UserRepository users;

    // Each test books on its own future day so tests never collide.
    private static int dayOffset = 10;

    private static synchronized LocalDate freshDay() {
        return LocalDate.now(ZONE).plusDays(dayOffset++);
    }

    private String register() throws Exception {
        String email = "user-" + UUID.randomUUID() + "@example.com";
        String body = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"%s","password":"secret123","fullName":"Test User"}""".formatted(email)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private String adminToken() throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"admin@example.com","password":"Admin@12345"}"""))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private String bookJson(LocalDate day, String time) {
        String start = ZonedDateTime.of(day, java.time.LocalTime.parse(time), ZONE).toOffsetDateTime().toString();
        return """
                {"providerId":%d,"serviceId":%d,"startsAt":"%s","notes":"First visit"}"""
                .formatted(DENTIST, CONSULTATION, start);
    }

    @Test
    void catalogIsPublic() throws Exception {
        mvc.perform(get("/api/services"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(3))))
                .andExpect(jsonPath("$[*].name", hasItem("Consultation")));
        mvc.perform(get("/api/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", hasItem("Dr. Ayesha Khan")));
    }

    @Test
    void bookingRequiresAuthentication() throws Exception {
        mvc.perform(post("/api/appointments").contentType(MediaType.APPLICATION_JSON).content(bookJson(freshDay(), "10:00")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"admin@example.com","password":"wrong-password"}"""))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void bookedSlotDisappearsFromAvailabilityAndCannotBeBookedTwice() throws Exception {
        LocalDate day = freshDay();
        String alice = register();
        String bob = register();

        // 09:00-17:00 with 30-min service and 15-min steps = 31 start times.
        mvc.perform(get("/api/providers/{id}/availability", DENTIST)
                        .param("serviceId", String.valueOf(CONSULTATION)).param("date", day.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots", hasSize(31)));

        mvc.perform(post("/api/appointments").header("Authorization", "Bearer " + alice)
                        .contentType(MediaType.APPLICATION_JSON).content(bookJson(day, "10:00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("BOOKED"))
                .andExpect(jsonPath("$.serviceName").value("Consultation"));

        // 09:45, 10:00 and 10:15 now overlap the 10:00-10:30 booking.
        mvc.perform(get("/api/providers/{id}/availability", DENTIST)
                        .param("serviceId", String.valueOf(CONSULTATION)).param("date", day.toString()))
                .andExpect(jsonPath("$.slots", hasSize(28)));

        mvc.perform(post("/api/appointments").header("Authorization", "Bearer " + bob)
                        .contentType(MediaType.APPLICATION_JSON).content(bookJson(day, "10:15")))
                .andExpect(status().isConflict());
    }

    @Test
    void databaseConstraintStopsRacingDoubleBookings() throws Exception {
        LocalDate day = freshDay();
        register();
        register();
        List<Long> customerIds = users.findAll().stream()
                .filter(u -> u.getEmail().startsWith("user-")).map(u -> u.getId()).limit(8).toList();
        var start = ZonedDateTime.of(day, java.time.LocalTime.of(14, 0), ZONE).toOffsetDateTime();

        ExecutorService pool = Executors.newFixedThreadPool(customerIds.size());
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Boolean>> results = customerIds.stream().map(id -> pool.submit(() -> {
            go.await();
            try {
                appointmentService.book(id, new AppointmentDtos.BookRequest(DENTIST, CONSULTATION, start, null));
                return true;
            } catch (RuntimeException e) {
                return false;
            }
        })).toList();
        go.countDown();

        long successes = 0;
        for (Future<Boolean> f : results) {
            if (f.get(30, TimeUnit.SECONDS)) successes++;
        }
        pool.shutdown();
        assertThat(successes).as("exactly one concurrent booking wins").isEqualTo(1);
    }

    @Test
    void bookingOutsideWorkingHoursIsRejected() throws Exception {
        String token = register();
        mvc.perform(post("/api/appointments").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(bookJson(freshDay(), "16:45")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("working hours")));
    }

    @Test
    void invalidBodyReturnsFieldErrors() throws Exception {
        String token = register();
        mvc.perform(post("/api/appointments").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"providerId\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.serviceId").exists())
                .andExpect(jsonPath("$.errors.startsAt").exists());
    }

    @Test
    void cancellingFreesTheSlotAndOnlyTheOwnerCanCancel() throws Exception {
        LocalDate day = freshDay();
        String owner = register();
        String stranger = register();

        String body = mvc.perform(post("/api/appointments").header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON).content(bookJson(day, "11:00")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(body, "$.id");

        mvc.perform(post("/api/appointments/{id}/cancel", id).header("Authorization", "Bearer " + stranger))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/appointments/{id}/cancel", id).header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // The same slot can be booked again.
        mvc.perform(post("/api/appointments").header("Authorization", "Bearer " + stranger)
                        .contentType(MediaType.APPLICATION_JSON).content(bookJson(day, "11:00")))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/appointments/me").header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.items[0].status").value("CANCELLED"))
                .andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    void onlyAdminsManageCatalogAndSeeAllAppointments() throws Exception {
        String customer = register();
        String admin = adminToken();
        String newService = """
                {"name":"Root canal %s","durationMinutes":90,"priceCents":800000}""".formatted(UUID.randomUUID());

        mvc.perform(post("/api/services").header("Authorization", "Bearer " + customer)
                        .contentType(MediaType.APPLICATION_JSON).content(newService))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/services").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content(newService))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.durationMinutes").value(90));

        LocalDate day = freshDay();
        mvc.perform(post("/api/appointments").header("Authorization", "Bearer " + customer)
                        .contentType(MediaType.APPLICATION_JSON).content(bookJson(day, "15:00")))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/appointments").param("date", day.toString()).header("Authorization", "Bearer " + customer))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/appointments").param("date", day.toString())
                        .param("providerId", String.valueOf(DENTIST)).header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)));
        mvc.perform(get("/api/appointments").param("date", day.toString()).header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)));
    }
}
