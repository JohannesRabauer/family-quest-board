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

@Entity
@Table(name = "task_comment")
public class TaskComment extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(optional = false)
    public Task task;

    @ManyToOne(optional = false)
    public AppUser author;

    public String text;
    public Instant createdAt;

    public static List<TaskComment> listFor(Task task) {
        return list("task = ?1 order by createdAt", task);
    }
}
