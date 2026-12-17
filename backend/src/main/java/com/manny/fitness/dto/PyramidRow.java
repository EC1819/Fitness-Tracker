package com.manny.fitness.dto;

// One row of the climbing pyramid: how many climbs were sent at one grade. climbingGrade is a label ("VB", "V3").
public record PyramidRow(String climbingGrade, long totalSends) {
}
