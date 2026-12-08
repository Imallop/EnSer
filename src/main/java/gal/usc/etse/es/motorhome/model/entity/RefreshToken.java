package gal.usc.etse.es.motorhome.model.entity;

import lombok.Getter;

@Getter
public class RefreshToken {
    private final String token;
    private final String user;
    private final long ttl;

    public RefreshToken(String token, String user, long ttl) {
        this.token = token;
        this.user = user;
        this.ttl = ttl;
    }
}
