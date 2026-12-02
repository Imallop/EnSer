package gal.usc.etse.es.motorhome.model.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "motorbikes")
@Getter
@Setter
public class Motorbike {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_username", nullable = false)
    private User owner;

    @Column(nullable = false)
    private String brand;

    @Column(nullable = false)
    private String model;

    @Column(nullable = false)
    private Integer year;

    @jakarta.persistence.Lob
    @Column
    private byte[] photo;

    @Column
    private Integer displacementCc;

    @Column
    private Double powerCv;

    @Column
    private Double weightKg;

    @Column(length = 80)
    private String category;

    @Column(length = 2000)
    private String description;

    public Motorbike() {
    }

    public Motorbike(User owner, String brand, String model, Integer year) {
        this.owner = owner;
        this.brand = brand;
        this.model = model;
        this.year = year;
    }
}
