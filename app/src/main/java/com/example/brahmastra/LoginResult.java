package com.example.brahmastra;

/**
 * Class to represent the result of a login attempt
 */
public class LoginResult {
    public final boolean isValid;
    public final boolean isAdmin;
    public final String employeeName;
    public final String role;
    public final String errorMessage;

    /**
     * Constructor for successful login
     * @param isValid Whether the login was successful
     * @param isAdmin Whether the user is an admin
     * @param employeeName The name of the employee
     * @param role The role of the employee
     */
    public LoginResult(boolean isValid, boolean isAdmin, String employeeName, String role) {
        this.isValid = isValid;
        this.isAdmin = isAdmin;
        this.employeeName = employeeName;
        this.role = role;
        this.errorMessage = null;
    }

    /**
     * Constructor for failed login
     * @param isValid Whether the login was successful
     * @param isAdmin Whether the user is an admin
     * @param employeeName The name of the employee
     * @param errorMessage The error message if login failed
     */
    public LoginResult(boolean isValid, boolean isAdmin, String employeeName, String errorMessage, boolean isError) {
        this.isValid = isValid;
        this.isAdmin = isAdmin;
        this.employeeName = employeeName;
        this.role = null;
        this.errorMessage = errorMessage;
    }

    public boolean isValid() {
        return isValid;
    }
    
    /**
     * Alias for isValid() for backward compatibility
     * @return Whether the login was successful
     */
    public boolean isSuccess() {
        return isValid;
    }

    public boolean isAdmin() {
        return isAdmin;
    }

    public String getEmployeeName() {
        return employeeName;
    }

    public String getRole() {
        return role;
    }

    public String getErrorMessage() {
        return errorMessage;
    }
} 