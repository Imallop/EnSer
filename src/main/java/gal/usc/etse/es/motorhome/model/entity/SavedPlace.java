package gal.usc.etse.es.motorhome.model.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Información del lugar: pública e inmutable o privada de su creador. */
@Entity
@Table(name = "saved_places")
@Getter @Setter
public class SavedPlace {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(nullable = false)
    private Place place;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_username", nullable = false)
    private User owner;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private PlaceType type;
    @Column(length = 255)
    private String name;
    @Column(length = 1000)
    private String description;
}
