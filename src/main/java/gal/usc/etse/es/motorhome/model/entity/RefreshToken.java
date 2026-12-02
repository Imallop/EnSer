package gal.usc.etse.es.motorhome.model.entity;

import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

@SuppressWarnings("unused")
@Getter
@Setter
@Accessors(chain = true)
public class RefreshToken {
    private String token;
    private String user;
    private long ttl;

    public RefreshToken() {
    }

    public RefreshToken(String token, String user, long ttl) {
        this.token = token;
        this.user = user;
        this.ttl = ttl;
    }
}
