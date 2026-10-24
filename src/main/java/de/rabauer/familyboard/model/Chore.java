package de.rabauer.familyboard.model;

import java.util.List;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An optional chore kids can pick themselves. */
@Entity
@Table(name = "chore")
public class Chore extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public String title;
    public String emoji;
    public int points;
    public Integer durationMinutes;
    public boolean active = true;

    public static List<Chore> listActive() {
        return list("active = true order by points, title");
    }

    public static List<Chore> listAllSorted() {
        return list("order by active desc, points, title");
    }
}
