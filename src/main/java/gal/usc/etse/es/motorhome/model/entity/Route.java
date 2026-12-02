package gal.usc.etse.es.motorhome.model.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "routes")
@Getter
@Setter
public class Route {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_username", nullable = false)
    private User owner;

    @Column(nullable = false)
    private String name;

    @Column
    private Boolean privateRoute = false;

    @Column(length = 2000)
    private String description;

    @Column
    private Double distanceKm;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "route", cascade = CascadeType.ALL, orphanRemoval = true)
    @jakarta.persistence.OrderBy("position ASC")
    private List<RouteWaypoint> waypoints = new ArrayList<>();

    // Perfil fijo de moto; preferencias Valhalla en el intervalo [0, 1].
    @Column
    private Double useHighways = 0.5;
    @Column
    private Double useTolls = 0.5;
    @Column
    private Double useTrails = 0.0;
    @Column
    private Double durationSeconds;
    @Column(columnDefinition = "text")
    private String geometry;
    @Column
    private LocalDateTime calculatedAt;

    @Column
    private Double useCurvature = 0.5;
    @Column
    private Double useLivingStreets = 0.1;
    @Column
    private Double useTracks = 0.0;
    @Column
    private Double useFerry = 0.0;
    @Column
    private Integer topSpeed = 90;

    public void invalidateCalculation() {
        distanceKm = null;
        durationSeconds = null;
        geometry = null;
        calculatedAt = null;
    }

    public Route() {
    }

    public Route(User owner, String name, String description, Double distanceKm, LocalDateTime createdAt) {
        this.owner = owner;
        this.name = name;
        this.description = description;
        this.distanceKm = distanceKm;
        this.createdAt = createdAt;
    }
}
