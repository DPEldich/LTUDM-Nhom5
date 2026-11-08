package com.algorithmstudio.model;

import java.io.Serializable;

/**
 * Model representing a user in Algorithm Studio.
 */
public class User implements Serializable {
    private String username;
    private String password;
    private String fullName;
    private String gender;
    private String dob;

    public User() {
    }

    public User(String username, String password, String fullName, String gender, String dob) {
        this.username = username;
        this.password = password;
        this.fullName = fullName;
        this.gender = gender;
        this.dob = dob;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getGender() {
        return gender != null ? gender : "";
    }

    public void setGender(String gender) {
        this.gender = gender;
    }

    public String getDob() {
        return dob != null ? dob : "";
    }

    public void setDob(String dob) {
        this.dob = dob;
    }

    public String getInitials() {
        String source = (fullName != null && !fullName.isBlank()) ? fullName : ((username != null && !username.isBlank()) ? username : "?");
        String[] parts = source.trim().split("\\s+");
        if (parts.length > 1) {
            return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase();
        } else if (source.length() >= 2) {
            return source.substring(0, 2).toUpperCase();
        } else {
            return source.toUpperCase();
        }
    }

    public String getFormattedDob() {
        if (dob == null || dob.isBlank()) {
            return "Chưa cập nhật";
        }
        String[] parts = dob.split("-");
        if (parts.length == 3) {
            return parts[2] + "/" + parts[1] + "/" + parts[0];
        }
        return dob;
    }
}
