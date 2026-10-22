package de.rabauer.familyboard.model;

import java.util.List;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An item in the reward shop. */
@Entity
@Table(name = "reward")
public class Reward extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public String title;
    public String emoji;
    public int cost;
    public boolean active = true;

    public static List<Reward> listActive() {
        return list("active = true order by cost, title");
    }

    public static List<Reward> listAllSorted() {
        return list("order by active desc, cost, title");
    }
}
