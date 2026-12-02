package gal.usc.etse.es.motorhome.model.dto;

public record TokenResponse(String id, String token, String name, String refreshToken,
                            long expiresIn, long refreshExpiresIn) {}
