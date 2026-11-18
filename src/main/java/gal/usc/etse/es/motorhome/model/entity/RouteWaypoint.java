package gal.usc.etse.es.motorhome.model.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "route_waypoints", uniqueConstraints =
        @UniqueConstraint(columnNames = {"route_id", "position"}))
@Getter @Setter
public class RouteWaypoint {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_id", nullable = false)
    private Route route;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "saved_place_id", nullable = false)
    private SavedPlace savedPlace;
    @Column(nullable = false)
    private Integer position;
}
