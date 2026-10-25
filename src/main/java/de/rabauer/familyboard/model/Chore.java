package de.rabauer.familyboard.model;

import java.util.List;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An extra ("Extra-Aufgabe") from the catalog that kids can pick once their duties are approved. */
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

    /** "So sieht fertig aus": what exactly has to be done. Copied into the picked task. */
    public String description;

    /** Kids have to ask; a parent says yes before the extra lands on the board. */
    public boolean needsPermission;

    /** An example photo of the finished extra (file in the uploads folder) and its thumbnail. */
    public String photoName;
    public String photoThumb;
    public boolean active = true;

    public static List<Chore> listActive() {
        return list("active = true order by points, title");
    }

    public static List<Chore> listAllSorted() {
        return list("order by active desc, points, title");
    }
}
