import javax.swing.*;
import java.awt.*;
import java.util.Arrays;

public class LoginFrame extends JFrame {
    private final StudentDAO studentDAO;
    private final UserDAO userDAO;
    private final boolean setupMode;

    private JTextField usernameField;
    private JPasswordField passwordField;
    private JPasswordField confirmPasswordField;

    public LoginFrame(StudentDAO studentDAO, UserDAO userDAO) {
        this.studentDAO = studentDAO;
        this.userDAO = userDAO;
        this.setupMode = !userDAO.hasAnyUsers();

        setTitle(setupMode ? "Attendance System - Initial Account Setup" : "Attendance System - Login");
        setSize(420, setupMode ? 270 : 210);
        setResizable(false);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        JPanel rootPanel = new JPanel(new BorderLayout(10, 10));
        rootPanel.setBorder(BorderFactory.createEmptyBorder(15, 20, 15, 20));

        JLabel headerLabel = new JLabel(
                setupMode
                        ? "No account found. Create the initial ADMIN account."
                        : "Please sign in to access the Attendance System.",
                SwingConstants.CENTER
        );
        headerLabel.setFont(new Font("Segoe UI", Font.BOLD, 12));
        rootPanel.add(headerLabel, BorderLayout.NORTH);

        JPanel formPanel = new JPanel(new GridLayout(setupMode ? 3 : 2, 2, 10, 10));
        formPanel.add(new JLabel("Username:"));
        usernameField = new JTextField();
        formPanel.add(usernameField);

        formPanel.add(new JLabel("Password:"));
        passwordField = new JPasswordField();
        formPanel.add(passwordField);

        if (setupMode) {
            formPanel.add(new JLabel("Confirm Password:"));
            confirmPasswordField = new JPasswordField();
            formPanel.add(confirmPasswordField);
        }

        rootPanel.add(formPanel, BorderLayout.CENTER);

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        JButton primaryBtn = new JButton(setupMode ? "Create Account" : "Login");
        JButton exitBtn = new JButton("Exit");

        primaryBtn.addActionListener(e -> {
            if (setupMode) {
                handleInitialSetup();
            } else {
                handleLogin();
            }
        });
        exitBtn.addActionListener(e -> System.exit(0));

        buttonPanel.add(primaryBtn);
        buttonPanel.add(exitBtn);
        rootPanel.add(buttonPanel, BorderLayout.SOUTH);

        setContentPane(rootPanel);
        getRootPane().setDefaultButton(primaryBtn);
        setVisible(true);
    }

    private void handleInitialSetup() {
        String username = usernameField.getText().trim();
        char[] password = passwordField.getPassword();
        char[] confirmPassword = confirmPasswordField.getPassword();

        try {
            if (username.length() < 3 || username.length() > 50) {
                JOptionPane.showMessageDialog(
                        this,
                        "Username must be between 3 and 50 characters.",
                        "Validation Error",
                        JOptionPane.ERROR_MESSAGE
                );
                return;
            }

            String passwordError = PasswordUtil.validatePasswordStrength(password);
            if (passwordError != null) {
                JOptionPane.showMessageDialog(
                        this,
                        passwordError,
                        "Validation Error",
                        JOptionPane.ERROR_MESSAGE
                );
                passwordField.setText("");
                confirmPasswordField.setText("");
                return;
            }

            if (!Arrays.equals(password, confirmPassword)) {
                JOptionPane.showMessageDialog(
                        this,
                        "Passwords do not match.",
                        "Validation Error",
                        JOptionPane.ERROR_MESSAGE
                );
                passwordField.setText("");
                confirmPasswordField.setText("");
                return;
            }

            boolean created = userDAO.createUser(username, password, Role.ADMIN);
            if (created) {
                JOptionPane.showMessageDialog(
                        this,
                        "ADMIN account created successfully! Please sign in.",
                        "Setup Complete",
                        JOptionPane.INFORMATION_MESSAGE
                );
                this.dispose();
                new LoginFrame(studentDAO, userDAO);
            } else {
                JOptionPane.showMessageDialog(
                        this,
                        "Could not create account. Username may already exist.",
                        "Error",
                        JOptionPane.ERROR_MESSAGE
                );
            }
        } finally {
            PasswordUtil.clearChars(password);
            PasswordUtil.clearChars(confirmPassword);
        }
    }

    private void handleLogin() {
        String username = usernameField.getText().trim();
        char[] password = passwordField.getPassword();

        if (username.isEmpty() || password.length == 0) {
            PasswordUtil.clearChars(password);
            JOptionPane.showMessageDialog(
                    this,
                    "Please enter both username and password.",
                    "Login Error",
                    JOptionPane.ERROR_MESSAGE
            );
            return;
        }

        UserDAO.AuthResult result = userDAO.authenticateWithResult(username, password);
        passwordField.setText("");

        switch (result.getStatus()) {
            case SUCCESS -> {
                if (result.getRole() == null) {
                    JOptionPane.showMessageDialog(
                            this,
                            "Unable to determine account role. Please contact an administrator.",
                            "System Error",
                            JOptionPane.ERROR_MESSAGE
                    );
                    passwordField.requestFocusInWindow();
                    return;
                }
                this.dispose();
                AttendanceApp.showMainMenu(studentDAO, userDAO, username, result.getRole());
            }
            case LOCKED -> {
                JOptionPane.showMessageDialog(
                        this,
                        "Account is temporarily locked due to too many failed login attempts.\n"
                                + "Please try again in " + formatLockoutTime(result.getRemainingLockSeconds()) + ".",
                        "Account Locked",
                        JOptionPane.WARNING_MESSAGE
                );
                passwordField.requestFocusInWindow();
            }
            case INVALID_CREDENTIALS -> {
                JOptionPane.showMessageDialog(
                        this,
                        "Invalid username or password.",
                        "Login Failed",
                        JOptionPane.ERROR_MESSAGE
                );
                passwordField.requestFocusInWindow();
            }
            case ERROR -> {
                JOptionPane.showMessageDialog(
                        this,
                        "Unable to sign in right now. Please try again.",
                        "System Error",
                        JOptionPane.ERROR_MESSAGE
                );
                passwordField.requestFocusInWindow();
            }
        }
    }

    private String formatLockoutTime(long totalSeconds) {
        long safeSeconds = Math.max(1L, totalSeconds);
        long minutes = safeSeconds / 60L;
        long seconds = safeSeconds % 60L;
        if (minutes > 0L) {
            return String.format("%d min %02d sec", minutes, seconds);
        }
        return seconds + " sec";
    }
}
