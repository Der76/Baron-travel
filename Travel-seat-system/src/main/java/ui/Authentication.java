package ui;

import dao.ActivityLogDao;
import dao.UserDao;
import model.User;

import java.util.Optional;

/** Login / logout handling. Every successful login and every logout is written to the audit log. */
public class Authentication {

    private final UserDao userDao;
    private final ActivityLogDao logDao;

    public Authentication(UserDao userDao, ActivityLogDao logDao) {
        this.userDao = userDao;
        this.logDao = logDao;
    }

    public Optional<User> login(String username, String password) {
        Optional<User> user = userDao.login(username, password);
        user.ifPresent(u -> logDao.logAction(u.id(), "LOGIN",
                "User " + u.username() + " (ID: " + u.id() + ") logged in."));
        return user;
    }

    public void logout(User user) {
        logDao.logAction(user.id(), "LOGOUT",
                "User " + user.username() + " (ID: " + user.id() + ") logged out.");
    }
}
