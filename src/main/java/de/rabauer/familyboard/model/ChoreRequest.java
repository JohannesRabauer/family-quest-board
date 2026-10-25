package de.rabauer.familyboard.model;

import java.time.Instant;
import java.util.List;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** A kid asking for an extra that needs a parent's yes; a yes turns it into a task on the board. */
@Entity
@Table(name = "chore_request")
public class ChoreRequest extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(optional = false)
    public Chore chore;

    @ManyToOne(optional = false)
    public AppUser user;

    public Instant createdAt;

    public static List<ChoreRequest> listOpen() {
        return list("order by createdAt");
    }

    public static List<ChoreRequest> listFor(AppUser user) {
        return list("user = ?1 order by createdAt", user);
    }
}
