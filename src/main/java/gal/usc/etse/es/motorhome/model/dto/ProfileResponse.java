package gal.usc.etse.es.motorhome.model.dto;
import gal.usc.etse.es.motorhome.model.entity.User;
public record ProfileResponse(String username, String name, String description) {
    public static ProfileResponse from(User user) {
        return new ProfileResponse(user.getUsername(), user.getName(), user.getDescription());
    }
}
