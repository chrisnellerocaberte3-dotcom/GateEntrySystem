package com.scc.ui;

import com.scc.dao.ActivityLogDao;
import com.scc.dao.GateEntryDao;
import com.scc.dao.VehicleDao;
import com.scc.dao.UserDao;
import com.scc.model.ActivityLog;
import com.scc.model.Vehicle;
import com.scc.model.User;

import java.sql.SQLException;
import java.util.List;
import java.util.Scanner;

public class AdminMenu {

    private static final List<String> VALID_ROLES = List.of("ADMIN", "GUARD", "RESIDENT");
    private static final List<String> VALID_STATUSES = List.of("APPROVED", "PENDING");

    private static final String ROW_FORMAT = "| %-5s | %-15s | %-12s | %-10s |%n";
    private static final String LOG_ROW_FORMAT = "| %-5s | %-8s | %-18s | %-35s | %-20s |%n";
    private static final String LOG_BORDER = "+" + "-".repeat(7) + "+" + "-".repeat(10) + "+"
            + "-".repeat(20) + "+" + "-".repeat(37) + "+" + "-".repeat(22) + "+";

    private static final String BORDER =
            "+" + "-".repeat(7) + "+" + "-".repeat(17) + "+" + "-".repeat(14) + "+" + "-".repeat(12) + "+";

    private final Scanner scanner;
    private final UserDao userDao;
    private final User admin;
    private final ActivityLogDao logDao = new ActivityLogDao();
    private final GateEntryDao gateDao = new GateEntryDao();
    private final VehicleDao vehicleDao = new VehicleDao();

    public AdminMenu(Scanner scanner, UserDao userDao, User admin) {
        this.scanner = scanner;
        this.userDao = userDao;
        this.admin = admin;
    }

    public void show() {
        boolean running = true;
        while (running) {
            System.out.println("\n=== ADMIN MENU (" + admin.fullName() + ") ===");
            System.out.println("1. Create User Account");
            System.out.println("2. View All System Users");
            System.out.println("3. View Pending Registrations");
            System.out.println("4. Approve User Account");
            System.out.println("5. Update User Role & Status");
            System.out.println("6. View System Audit Logs");
            System.out.println("7. Delete User Account");
            System.out.println("8. Manage Vehicles");
            System.out.println("0. Logout");
            System.out.print("Choose: ");

            switch (scanner.nextLine().trim()) {
                case "1" -> createUser();
                case "2" -> viewAllUsers();
                case "3" -> viewPendingUsers();
                case "4" -> approveUser();
                case "5" -> updateUser();
                case "6" -> auditLogMenu();
                case "7" -> deleteUser();
                case "8" -> vehicleMenu();
                case "0" -> running = false;
                default -> System.out.println("Invalid choice. Try again.");
            }
        }
    }

    // ---------- menu actions ----------

    private void createUser() {
        try {
            System.out.println("\n--- Create User Account ---");

            String username;
            while (true) {
                System.out.print("Enter new username (0 to cancel): ");
                username = scanner.nextLine().trim();
                if (username.equals("0")) {
                    System.out.println("Create cancelled.");
                    return;
                }
                if (username.isEmpty()) {
                    System.out.println("Username cannot be empty.");
                    continue;
                }
                if (userDao.usernameExists(username)) {
                    System.out.println("Username '" + username + "' is already taken. Try again.");
                    continue;
                }
                break;
            }

            String password;
            while (true) {
                System.out.print("Enter password (0 to cancel): ");
                password = scanner.nextLine().trim();
                if (password.equals("0")) {
                    System.out.println("Create cancelled.");
                    return;
                }
                if (password.isEmpty()) {
                    System.out.println("Password cannot be empty.");
                    continue;
                }
                break;
            }

            String fullName;
            while (true) {
                System.out.print("Enter full name (0 to cancel): ");
                fullName = scanner.nextLine().trim();
                if (fullName.equals("0")) {
                    System.out.println("Create cancelled.");
                    return;
                }
                if (fullName.isEmpty()) {
                    System.out.println("Full name cannot be empty.");
                    continue;
                }
                break;
            }

            String role = readValidRole();
            if (role == null) {
                System.out.println("Create cancelled.");
                return;
            }

            String status = readValidStatus();
            if (status == null) {
                System.out.println("Create cancelled.");
                return;
            }

            // address is only needed for residents (saved in the Resident table)
            String address = null;
            if (role.equals("RESIDENT")) {
                while (true) {
                    System.out.print("Enter address, e.g. Block 3 Lot 12 (0 to cancel): ");
                    address = scanner.nextLine().trim();
                    if (address.equals("0")) {
                        System.out.println("Create cancelled.");
                        return;
                    }
                    if (address.isEmpty()) {
                        System.out.println("Address cannot be empty.");
                        continue;
                    }
                    break;
                }
            }

            int newId = userDao.createUser(username, password, fullName, role, status);
            if (newId > 0) {
                System.out.printf("SUCCESS: User '%s' (ID %d, role %s, status %s) has been CREATED.%n",
                        username, newId, role, status);
                logDao.logAction(admin.id(), "USER_CREATED",
                        "Admin [" + admin.id() + "] created User " + newId + " (" + username + ") as " + role);
                if (address != null) {
                    gateDao.addResident(fullName, address, status);
                    System.out.println("Resident record saved. Address: " + address);
                }
            } else {
                System.out.println("Create failed: the user could not be saved.");
            }
        } catch (SQLException e) {
            System.out.println("Error creating user: " + e.getMessage());
        }
    }

    private void viewAllUsers() {
        try {
            System.out.println("\n--- All System Users ---");
            printUserTable(userDao.getAllUsers());
        } catch (SQLException e) {
            System.out.println("Error loading users: " + e.getMessage());
        }
    }

    private void viewPendingUsers() {
        try {
            System.out.println("\n--- Pending Registrations ---");
            printUserTable(userDao.getPendingUsers());
        } catch (SQLException e) {
            System.out.println("Error loading pending users: " + e.getMessage());
        }
    }

    private void approveUser() {
        try {
            List<User> pending = userDao.getPendingUsers();
            System.out.println("\n--- Approve User Account ---");
            printUserTable(pending);
            if (pending.isEmpty()) {
                return;
            }

            while (true) {
                int targetId = readIntInput("Enter Target User ID to approve (0 to cancel): ");
                if (targetId == 0) {
                    System.out.println("Approval cancelled.");
                    return;
                }

                User target = pending.stream().filter(u -> u.id() == targetId).findFirst().orElse(null);
                if (target == null) {
                    System.out.println("ID " + targetId + " is not in the pending list. Try again.");
                    continue;
                }

                if (userDao.approveUser(targetId)) {
                    System.out.printf("SUCCESS: User '%s' (ID %d, role %s) has been APPROVED.%n",
                            target.username(), target.id(), target.role());
                    logDao.logAction(admin.id(), "USER_APPROVED",
                            "Admin [" + admin.id() + "] approved account for User ID " + target.id());
                } else {
                    System.out.println("Approval failed: the account may have been changed already.");
                }
                return;
            }
        } catch (SQLException e) {
            System.out.println("Error approving user: " + e.getMessage());
        }
    }

    private void updateUser() {
        try {
            List<User> users = userDao.getAllUsers();
            System.out.println("\n--- Update User Role & Status ---");
            printUserTable(users);
            if (users.isEmpty()) {
                return;
            }

            // Step 1: target user ID
            User target;
            while (true) {
                int targetId = readIntInput("Enter Target User ID to update (0 to cancel): ");
                if (targetId == 0) {
                    System.out.println("Update cancelled.");
                    return;
                }
                if (targetId == admin.id()) {
                    System.out.println("WARNING: Modifying the currently active admin account is restricted.");
                    continue;
                }
                target = users.stream().filter(u -> u.id() == targetId).findFirst().orElse(null);
                if (target == null) {
                    System.out.println("No user found with ID " + targetId + ". Try again.");
                    continue;
                }
                break;
            }

            // Step 2: new role
            String newRole = readValidRole();
            if (newRole == null) {
                System.out.println("Update cancelled.");
                return;
            }

            // Step 3: new status
            String newStatus = readValidStatus();
            if (newStatus == null) {
                System.out.println("Update cancelled.");
                return;
            }

            if (userDao.updateUserRoleAndStatus(target.id(), newRole, newStatus)) {
                System.out.printf("SUCCESS: User '%s' (ID %d) updated: role %s -> %s, status %s -> %s.%n",
                        target.username(), target.id(),
                        target.role(), newRole, target.status(), newStatus);
                logDao.logAction(admin.id(), "USER_UPDATED",
                        "Admin [" + admin.id() + "] changed User " + target.id()
                                + " to role " + newRole + ", status " + newStatus);
            } else {
                System.out.println("Update failed: user not found.");
            }
        } catch (SQLException e) {
            System.out.println("Error updating user: " + e.getMessage());
        }
    }

    private void deleteUser() {
        try {
            List<User> users = userDao.getAllUsers();
            System.out.println("\n--- Delete User Account ---");
            printUserTable(users);
            if (users.isEmpty()) {
                return;
            }

            User target;
            while (true) {
                int targetId = readIntInput("Enter Target User ID to delete (0 to cancel): ");
                if (targetId == 0) {
                    System.out.println("Delete cancelled.");
                    return;
                }
                if (targetId == admin.id()) {
                    System.out.println("WARNING: You cannot delete the currently active admin account.");
                    continue;
                }
                target = users.stream().filter(u -> u.id() == targetId).findFirst().orElse(null);
                if (target == null) {
                    System.out.println("No user found with ID " + targetId + ". Try again.");
                    continue;
                }
                break;
            }

            System.out.printf("%nWARNING: This permanently deletes user '%s' (ID %d, role %s).%n",
                    target.username(), target.id(), target.role());
            System.out.print("Type CONFIRM to proceed (anything else cancels): ");
            if (!scanner.nextLine().trim().equals("CONFIRM")) {
                System.out.println("Delete cancelled. No user was deleted.");
                return;
            }

            if (userDao.deleteUser(target.id())) {
                System.out.printf("SUCCESS: User '%s' (ID %d) has been DELETED.%n",
                        target.username(), target.id());
                logDao.logAction(admin.id(), "USER_DELETED",
                        "Admin [" + admin.id() + "] deleted User " + target.id()
                                + " (" + target.username() + ")");
            } else {
                System.out.println("Delete failed: user not found.");
            }
        } catch (SQLException e) {
            System.out.println("Error deleting user: " + e.getMessage());
            System.out.println("Hint: this user may still have related records (e.g. logs or visitors). "
                    + "Consider setting their status to a non-approved value instead.");
        }
    }

    // ---------- vehicles ----------

    private static final String VEH_ROW_FORMAT = "| %-5s | %-11s | %-20s | %-15s | %-15s | %-12s |%n";
    private static final String VEH_BORDER = "+" + "-".repeat(7) + "+" + "-".repeat(13) + "+"
            + "-".repeat(22) + "+" + "-".repeat(17) + "+" + "-".repeat(17) + "+" + "-".repeat(14) + "+";
    private void vehicleMenu() {
        boolean back = false;
        while (!back) {
            System.out.println("\n========= MANAGE VEHICLES ==========");
            System.out.println("1. View All Vehicles");
            System.out.println("2. Add Vehicle to Resident");
            System.out.println("3. Delete Vehicle");
            System.out.println("0. Back");
            System.out.print("Choose: ");

            switch (scanner.nextLine().trim()) {
                case "1" -> viewVehicles();
                case "2" -> addVehicle();
                case "3" -> deleteVehicle();
                case "0" -> back = true;
                default -> System.out.println("Invalid choice. Try again.");
            }
        }
    }

    private void viewVehicles() {
        try {
            System.out.println("\n--- All Vehicles ---");
            printVehicleTable(vehicleDao.getAllVehicles());
        } catch (SQLException e) {
            System.out.println("Error loading vehicles: " + e.getMessage());
        }
    }

    private void addVehicle() {
        try {


            System.out.println("\n--- Add Vehicle to Resident ---");
            List<String[]> residents = gateDao.searchResidents("");
            if (residents.isEmpty()) {
                System.out.println("(no residents found - create a resident first)");
                return;
            }
            System.out.printf("%-5s %-20s %-18s%n", "ID", "Resident", "Address");
            for (String[] r : residents) {
                System.out.printf("%-5s %-20s %-18s%n", r[0], fit(r[1], 20), fit(r[2], 18));
            }

            int residentId;
            while (true) {
                residentId = readIntInput("Enter Resident ID (0 to cancel): ");
                if (residentId == 0) {
                    System.out.println("Add vehicle cancelled.");
                    return;
                }
                final int chosen = residentId;
                if (residents.stream().noneMatch(r -> r[0].equals(String.valueOf(chosen)))) {
                    System.out.println("No resident with ID " + residentId + ". Try again.");
                    continue;
                }
                break;
            }

            String plate;
            while (true) {
                System.out.print("Enter plate number (0 to cancel): ");
                plate = scanner.nextLine().trim().toUpperCase();
                if (plate.equals("0")) {
                    System.out.println("Add vehicle cancelled.");
                    return;
                }
                if (plate.isEmpty()) {
                    System.out.println("Plate number cannot be empty.");
                    continue;
                }
                if (vehicleDao.plateExists(plate)) {
                    System.out.println("Plate '" + plate + "' is already registered. Try again.");
                    continue;
                }
                break;
            }

            String vehicleType;
            while (true) {
                System.out.print("Enter vehicle type (0 to cancel): ");
                vehicleType = scanner.nextLine().trim();
                if (vehicleType.equals("0")) {
                    System.out.println("Add vehicle cancelled.");
                    return;
                }
                if (vehicleType.isEmpty()) {
                    System.out.println("Vehicle type cannot be empty.");
                    continue;
                }
                break;
            }

            String vehicleColor;
            while (true) {
                System.out.print("Enter vehicle color (0 to cancel): ");
                vehicleColor = scanner.nextLine().trim();
                if (vehicleColor.equals("0")) {
                    System.out.println("Add vehicle cancelled.");
                    return;
                }
                if (vehicleColor.isEmpty()) {
                    System.out.println("Vehicle color cannot be empty.");
                    continue;
                }
                break;
            }

            int newId = vehicleDao.addVehicle(residentId, plate, vehicleType, vehicleColor);
            if (newId > 0) {
                System.out.printf("SUCCESS: Vehicle %s (ID %d) added to resident ID %d.%n", plate, newId, residentId);
                logDao.logAction(admin.id(), "VEHICLE_ADDED",
                        "Admin [" + admin.id() + "] added vehicle " + plate + " to resident ID " + residentId);
            } else {
                System.out.println("Add failed: the vehicle could not be saved.");
            }
        } catch (SQLException e) {
            System.out.println("Error adding vehicle: " + e.getMessage());
        }
    }

    private void deleteVehicle() {
        try {
            List<Vehicle> vehicles = vehicleDao.getAllVehicles();
            System.out.println("\n--- Delete Vehicle ---");
            printVehicleTable(vehicles);
            if (vehicles.isEmpty()) {
                return;
            }

            Vehicle target;
            while (true) {
                int id = readIntInput("Enter Vehicle ID to delete (0 to cancel): ");
                if (id == 0) {
                    System.out.println("Delete cancelled.");
                    return;
                }
                target = vehicles.stream().filter(v -> v.vehicleId() == id).findFirst().orElse(null);
                if (target == null) {
                    System.out.println("No vehicle found with ID " + id + ". Try again.");
                    continue;
                }
                break;
            }

            System.out.printf("%nWARNING: This permanently deletes vehicle '%s' (ID %d).%n",
                    target.plateNumber(), target.vehicleId());
            System.out.print("Type CONFIRM to proceed (anything else cancels): ");
            if (!scanner.nextLine().trim().equals("CONFIRM")) {
                System.out.println("Delete cancelled. No vehicle was deleted.");
                return;
            }

            if (vehicleDao.deleteVehicle(target.vehicleId())) {
                System.out.printf("SUCCESS: Vehicle '%s' has been DELETED.%n", target.plateNumber());
                logDao.logAction(admin.id(), "VEHICLE_DELETED",
                        "Admin [" + admin.id() + "] deleted vehicle " + target.plateNumber()
                                + " (ID " + target.vehicleId() + ")");
            } else {
                System.out.println("Delete failed: vehicle not found.");
            }
        } catch (SQLException e) {
            System.out.println("Error deleting vehicle: " + e.getMessage());
        }
    }

    private void printVehicleTable(List<Vehicle> vehicles) {
        if (vehicles.isEmpty()) {
            System.out.println("(no vehicles found)");
            return;
        }
        System.out.println(VEH_BORDER);
        System.out.printf(VEH_ROW_FORMAT, "ID", "Resident ID", "Resident", "Plate No.", "Vehicle Type", "Color");
        System.out.println(VEH_BORDER);
        for (Vehicle v : vehicles) {
            System.out.printf(VEH_ROW_FORMAT,
                    v.vehicleId(),
                    v.residentId(),
                    fit(v.residentName(), 20),
                    fit(v.plateNumber(), 15),
                    fit(String.valueOf(v.vehicleId()), 15),
                    fit(v.vehicleColor(), 12));
        }
        System.out.println(VEH_BORDER);
        System.out.println(vehicles.size() + " record(s)");
    }

    // ---------- audit logs ----------

    private void auditLogMenu() {
        boolean back = false;
        while (!back) {
            System.out.println("\n--- SYSTEM AUDIT LOGS ---");
            System.out.println("1. View All System Logs");
            System.out.println("2. Filter Logs by User ID");
            System.out.println("3. Clear Historical Logs");
            System.out.println("0. Back");
            System.out.print("Choose: ");

            switch (scanner.nextLine().trim()) {
                case "1" -> viewAllLogs();
                case "2" -> filterLogsByUser();
                case "3" -> clearLogs();
                case "0" -> back = true;
                default -> System.out.println("Invalid choice. Try again.");
            }
        }
    }

    private void viewAllLogs() {
        try {
            System.out.println("\n--- All System Logs (newest first) ---");
            printLogTable(logDao.getAllLogs());
        } catch (SQLException e) {
            System.out.println("Error loading logs: " + e.getMessage());
        }
    }

    private void filterLogsByUser() {
        try {
            int userId = readIntInput("Enter User ID to filter by (0 to cancel): ");
            if (userId == 0) {
                System.out.println("Filter cancelled.");
                return;
            }
            System.out.println("\n--- Logs for User ID " + userId + " ---");
            printLogTable(logDao.getLogsByUserId(userId));
        } catch (SQLException e) {
            System.out.println("Error loading logs: " + e.getMessage());
        }
    }

    private void clearLogs() {
        try {
            System.out.println("\nWARNING: This permanently deletes ALL audit log entries.");
            System.out.print("Type CONFIRM to proceed (anything else cancels): ");
            if (!scanner.nextLine().trim().equals("CONFIRM")) {
                System.out.println("Clear cancelled. No logs were deleted.");
                return;
            }
            int removed = logDao.clearLogs();
            logDao.logAction(admin.id(), "LOGS_CLEARED",
                    "Admin [" + admin.id() + "] cleared " + removed + " audit log entries");
            System.out.println("SUCCESS: " + removed + " log entries cleared.");
        } catch (SQLException e) {
            System.out.println("Error clearing logs: " + e.getMessage());
        }
    }

    private void printLogTable(List<ActivityLog> logs) {
        if (logs.isEmpty()) {
            System.out.println("(no log entries found)");
            return;
        }
        System.out.println(LOG_BORDER);
        System.out.printf(LOG_ROW_FORMAT, "ID", "User ID", "Action", "Description", "Timestamp");
        System.out.println(LOG_BORDER);
        for (ActivityLog l : logs) {
            System.out.printf(LOG_ROW_FORMAT,
                    l.logId(), l.userId(), fit(l.action(), 18), fit(l.description(), 35), fit(l.timestamp(), 20));
        }
        System.out.println(LOG_BORDER);
        System.out.println(logs.size() + " record(s)");
    }

    // ---------- input validation wrappers ----------

    private int readIntInput(String prompt) {
        while (true) {
            System.out.print(prompt);
            String input = scanner.nextLine().trim();
            try {
                return Integer.parseInt(input);
            } catch (NumberFormatException e) {
                System.out.println("Invalid input. Please enter a whole number.");
            }
        }
    }

    private String readValidRole() {
        while (true) {
            System.out.print("Enter new role " + VALID_ROLES + " (0 to cancel): ");
            String input = scanner.nextLine().trim().toUpperCase();
            if (input.equals("0")) {
                return null;
            }
            if (VALID_ROLES.contains(input)) {
                return input;
            }
            System.out.println("Invalid role. Choose one of: " + String.join(", ", VALID_ROLES));
        }
    }

    private String readValidStatus() {
        while (true) {
            System.out.print("Enter new status " + VALID_STATUSES + " (0 to cancel): ");
            String input = scanner.nextLine().trim().toUpperCase();
            if (input.equals("0")) {
                return null;
            }
            if (VALID_STATUSES.contains(input)) {
                return input;
            }
            System.out.println("Invalid status. Choose one of: " + String.join(", ", VALID_STATUSES));
        }
    }

    // ---------- table helper ----------

    private void printUserTable(List<User> users) {
        if (users.isEmpty()) {
            System.out.println("(no records found)");
            return;
        }
        System.out.println(BORDER);
        System.out.printf(ROW_FORMAT, "ID", "Username", "Role", "Status");
        System.out.println(BORDER);
        for (User u : users) {
            System.out.printf(ROW_FORMAT,
                    u.id(), fit(u.username(), 15), fit(u.role(), 12), fit(u.status(), 10));
        }
        System.out.println(BORDER);
        System.out.println(users.size() + " record(s)");
    }

    private static String fit(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max - 1) + "~";
    }
    }