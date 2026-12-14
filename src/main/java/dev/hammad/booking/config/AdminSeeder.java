package dev.hammad.booking.config;

import dev.hammad.booking.auth.Role;
import dev.hammad.booking.auth.User;
import dev.hammad.booking.auth.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the first admin account from configuration if it does not exist yet. */
@Component
public class AdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AppProperties props;

    public AdminSeeder(UserRepository users, PasswordEncoder encoder, AppProperties props) {
        this.users = users;
        this.encoder = encoder;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        String email = props.admin().email().toLowerCase();
        if (!users.existsByEmail(email)) {
            users.save(new User(email, encoder.encode(props.admin().password()), "Administrator", Role.ADMIN));
            log.info("Created admin user {}", email);
        }
    }
}
