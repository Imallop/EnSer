package gal.usc.etse.es.motorhome.model.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Coordenadas compartidas; nunca contiene nombres ni información personal. */
@Entity
@Table(name = "places")
@Getter @Setter
public class Place {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Double latitude;
    @Column(nullable = false)
    private Double longitude;
    public Place() { }
    public Place(Double latitude, Double longitude) {
        this.latitude = latitude;
        this.longitude = longitude;
    }
}
