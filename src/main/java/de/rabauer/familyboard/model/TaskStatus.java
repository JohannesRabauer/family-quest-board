package de.rabauer.familyboard.model;

public enum TaskStatus {
    TODO,
    DOING,
    DONE,
    APPROVED;

    public boolean isOpen() {
        return this == TODO || this == DOING;
    }

    public boolean isFinished() {
        return this == DONE || this == APPROVED;
    }

    /** The column a task is shown in; approved tasks stay in "Done". */
    public TaskStatus column() {
        return this == APPROVED ? DONE : this;
    }
}
