package de.rabauer.familyboard.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** One row of the points ledger. Balances are always derived from these rows. */
@Entity
@Table(name = "point_entry")
public class PointEntry extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(optional = false)
    public AppUser user;

    public int delta;

    @Enumerated(EnumType.STRING)
    public PointReason reason;

    public String note;

    @ManyToOne
    public Task task;

    @ManyToOne
    public Reward reward;

    @ManyToOne
    public AppUser createdBy;

    public Instant createdAt;

    /** The day these points count for; points are only valid on their own day. */
    public LocalDate validOn;

    /** Redemptions stay unconfirmed until a parent confirms them; everything else is confirmed at once. */
    public boolean confirmed;

    /** The price of a redemption as a positive number. */
    public int cost() {
        return -delta;
    }

    public static List<PointEntry> listFor(AppUser user) {
        return list("user = ?1 order by createdAt desc, id desc", user);
    }

    public static List<PointEntry> listPendingRedemptions() {
        return list("reason = ?1 and confirmed = false order by createdAt", PointReason.REDEEM);
    }
}
