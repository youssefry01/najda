package com.najda.backend.support;

import com.najda.backend.user.model.Role;
import com.najda.backend.user.model.User;

/** Ready-made accounts for tests. */
public final class TestUsers {

    private TestUsers() {}

    public static User user(long id, String roleName) {
        Role role = new Role();
        role.setRoleName(roleName);
        User user = new User();
        user.setId(id);
        user.setFirebaseUid("uid-" + id);
        user.setFirstName("User");
        user.setLastName(String.valueOf(id));
        user.setEmail("user" + id + "@example.com");
        user.setRole(role);
        user.setEnabled(true);
        return user;
    }

    public static User disabled(long id, String roleName) {
        User user = user(id, roleName);
        user.setEnabled(false);
        return user;
    }
}
