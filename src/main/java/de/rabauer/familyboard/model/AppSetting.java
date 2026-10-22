package de.rabauer.familyboard.model;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Small key/value store for generated values such as the VAPID key pair. */
@Entity
@Table(name = "app_setting")
public class AppSetting extends PanacheEntityBase {

    @Id
    @Column(name = "setting_key")
    public String key;

    @Column(name = "setting_value")
    public String value;
}
