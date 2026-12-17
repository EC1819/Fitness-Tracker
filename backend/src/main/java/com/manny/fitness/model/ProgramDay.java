package com.manny.fitness.model;

import jakarta.persistence.*;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "program_days")
public class ProgramDay {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 1 = Monday ... 7 = Sunday, the same numbering as java.time.DayOfWeek.getValue()
    @Column(name = "day_of_week", nullable = false, unique = true)
    private Integer dayOfWeek;

    @Enumerated(EnumType.STRING)
    @Column(name = "session_type", nullable = false, length = 10)
    private SessionType sessionType;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 100)
    private String location;

    @Column(name = "start_time")
    private LocalTime startTime;

    @OneToMany(mappedBy = "programDay", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    private List<PlannedExercise> exercises = new ArrayList<>();

    protected ProgramDay() {
    }

    public ProgramDay(Integer dayOfWeek, SessionType sessionType, String name, String location, LocalTime startTime) {
        this.dayOfWeek = dayOfWeek;
        this.sessionType = sessionType;
        this.name = name;
        this.location = location;
        this.startTime = startTime;
    }

    // Changes the day itself. dayOfWeek and id stay, so logged workouts remain linked.
    public void update(SessionType sessionType, String name, String location, LocalTime startTime) {
        this.sessionType = sessionType;
        this.name = name;
        this.location = location;
        this.startTime = startTime;
    }

    // orphanRemoval deletes the rows of the exercises removed here.
    public void clearExercises() {
        exercises.clear();
    }

    public void addExercise(PlannedExercise exercise) {
        exercise.setProgramDay(this);
        exercises.add(exercise);
    }

    public Long getId() {
        return id;
    }

    public Integer getDayOfWeek() {
        return dayOfWeek;
    }

    public SessionType getSessionType() {
        return sessionType;
    }

    public String getName() {
        return name;
    }

    public String getLocation() {
        return location;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public List<PlannedExercise> getExercises() {
        return exercises;
    }
}
