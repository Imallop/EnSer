package gal.usc.etse.es.motorhome.repository;

import gal.usc.etse.es.motorhome.model.entity.RefreshToken;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class RefreshTokenRepository {
    private static final String TOKEN_PREFIX = "motorhome:refresh:token:";
    private static final String USER_PREFIX = "motorhome:refresh:user:";

    // Redis ejecuta cada script completo sin intercalar otras peticiones.
    private static final DefaultRedisScript<Long> SAVE = new DefaultRedisScript<>("""
            local previous = redis.call('GET', KEYS[1])
            if previous then redis.call('DEL', ARGV[1] .. previous) end
            redis.call('SET', KEYS[1], ARGV[2], 'EX', ARGV[4])
            redis.call('SET', KEYS[2], ARGV[3], 'EX', ARGV[4])
            return 1
            """, Long.class);
    private static final DefaultRedisScript<Long> ROTATE = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) ~= ARGV[1]
                or redis.call('GET', KEYS[2]) ~= ARGV[2] then return 0 end
            redis.call('DEL', KEYS[1])
            redis.call('SET', KEYS[2], ARGV[3], 'EX', ARGV[4])
            redis.call('SET', KEYS[3], ARGV[1], 'EX', ARGV[4])
            return 1
            """, Long.class);
    private static final DefaultRedisScript<Long> DELETE = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) ~= ARGV[1] then return 0 end
            redis.call('DEL', KEYS[1])
            if redis.call('GET', KEYS[2]) == ARGV[2] then redis.call('DEL', KEYS[2]) end
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;

    public RefreshTokenRepository(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public Optional<RefreshToken> findById(String token) {
        String username = redis.opsForValue().get(TOKEN_PREFIX + token);
        return Optional.ofNullable(username).map(user -> new RefreshToken(token, user, 0));
    }

    public void save(RefreshToken token) {
        redis.execute(SAVE, List.of(USER_PREFIX + token.getUser(), TOKEN_PREFIX + token.getToken()),
                TOKEN_PREFIX, token.getToken(), token.getUser(), Long.toString(token.getTtl()));
    }

    public boolean rotate(RefreshToken previous, RefreshToken replacement) {
        return Long.valueOf(1).equals(redis.execute(ROTATE,
                List.of(TOKEN_PREFIX + previous.getToken(), USER_PREFIX + previous.getUser(),
                        TOKEN_PREFIX + replacement.getToken()),
                previous.getUser(), previous.getToken(), replacement.getToken(), Long.toString(replacement.getTtl())));
    }

    public void invalidateUser(String username) {
        redis.execute(new DefaultRedisScript<Long>("""
                local token = redis.call('GET', KEYS[1])
                if token then redis.call('DEL', ARGV[1] .. token) end
                redis.call('DEL', KEYS[1])
                return 1
                """, Long.class), List.of(USER_PREFIX + username), TOKEN_PREFIX);
    }

    public void delete(RefreshToken token) {
        redis.execute(DELETE, List.of(TOKEN_PREFIX + token.getToken(), USER_PREFIX + token.getUser()),
                token.getUser(), token.getToken());
    }
}
