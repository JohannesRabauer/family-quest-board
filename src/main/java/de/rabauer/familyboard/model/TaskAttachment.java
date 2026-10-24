package de.rabauer.familyboard.model;

import java.time.Instant;
import java.util.List;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** A photo on a task; the file itself is stored in the uploads folder under {@link #storedName}. */
@Entity
@Table(name = "task_attachment")
public class TaskAttachment extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(optional = false)
    public Task task;

    @ManyToOne(optional = false)
    public AppUser uploader;

    /** The name the file had on the uploader's device. */
    public String fileName;

    public String contentType;

    @Column(name = "size_bytes")
    public long size;

    public String storedName;

    /** A small JPEG for galleries and cards; {@code null} when none could be made (then the original is used). */
    public String thumbName;

    public Instant createdAt;

    public static List<TaskAttachment> listFor(Task task) {
        return list("task = ?1 order by createdAt, id", task);
    }
}
