package com.scc.model;

/** One row of the Vehicle table, plus the owner's name for display. */
public record Vehicle(
        int vehicleId,
        int residentId,
        String residentName,
        String plateNumber,
        String vehicleType,
        String vehicleColor) {
}