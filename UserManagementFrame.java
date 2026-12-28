import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.Arrays;
import java.util.List;

public class UserManagementFrame extends JFrame {
    private final JFrame parent;
    private final UserDAO userDAO;
    private final String currentUsername;
    private final Role currentRole;
    private final Runnable onSelfDemoted;

    private DefaultTableModel tableModel;
    private JTable userTable;
    private JTextField usernameField;
    private JPasswordField passwordField;
    private JPasswordField confirmPasswordField;
    private JComboBox<Role> createRoleCombo;
    private JComboBox<Role> updateRoleCombo;

    public UserManagementFrame(JFrame parent, UserDAO userDAO, String currentUsername, Role currentRole,
                               Runnable onSelfDemoted) {
        this.parent = parent;
        this.userDAO = userDAO;
        this.currentUsername = currentUsername;
        this.currentRole = currentRole;
        this.onSelfDemoted = onSelfDemoted;

        if (currentRole == null || !currentRole.canManageUsers()) {
            JOptionPane.showMessageDialog(
                    parent,
                    "Access denied. Only ADMIN can manage users.",
                    "Unauthorized",
                    JOptionPane.ERROR_MESSAGE
            );
            dispose();
            return;
        }

        setTitle("User Management (ADMIN)");
        setSize(760, 500);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLayout(new BorderLayout(10, 10));

        String[] columns = {"ID", "Username", "Role", "Failed Attempts", "Locked Until", "Created At"};
        tableModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        userTable = new JTable(tableModel);
        userTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        add(new JScrollPane(userTable), BorderLayout.CENTER);

        JPanel southPanel = new JPanel(new BorderLayout(10, 10));
        southPanel.setBorder(BorderFactory.createEmptyBorder(0, 10, 10, 10));

        JPanel createPanel = new JPanel(new GridLayout(5, 2, 8, 6));
        createPanel.setBorder(BorderFactory.createTitledBorder("Create User"));
        createPanel.add(new JLabel("Username:"));
        usernameField = new JTextField();
        createPanel.add(usernameField);

        createPanel.add(new JLabel("Password:"));
        passwordField = new JPasswordField();
        createPanel.add(passwordField);

        createPanel.add(new JLabel("Confirm Password:"));
        confirmPasswordField = new JPasswordField();
        createPanel.add(confirmPasswordField);

        createPanel.add(new JLabel("Role:"));
        createRoleCombo = new JComboBox<>(Role.values());
        createPanel.add(createRoleCombo);

        JButton createBtn = new JButton("Create User");
        createBtn.addActionListener(e -> handleCreateUser());
        createPanel.add(new JLabel());
        createPanel.add(createBtn);

        JPanel rolePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 6));
        rolePanel.setBorder(BorderFactory.createTitledBorder("Change Selected User Role"));
        rolePanel.add(new JLabel("New Role:"));
        updateRoleCombo = new JComboBox<>(Role.values());
        rolePanel.add(updateRoleCombo);

        JButton updateRoleBtn = new JButton("Update Role");
        updateRoleBtn.addActionListener(e -> handleUpdateRole());
        rolePanel.add(updateRoleBtn);

        JButton refreshBtn = new JButton("Refresh");
        refreshBtn.addActionListener(e -> loadUsers());
        rolePanel.add(refreshBtn);

        JButton backBtn = new JButton("Back");
        backBtn.addActionListener(e -> {
            dispose();
            if (parent != null) {
                parent.setVisible(true);
            }
        });
        rolePanel.add(backBtn);

        southPanel.add(createPanel, BorderLayout.CENTER);
        southPanel.add(rolePanel, BorderLayout.SOUTH);
        add(southPanel, BorderLayout.SOUTH);

        loadUsers();
        setVisible(true);
    }

    private void loadUsers() {
        tableModel.setRowCount(0);
        try {
            List<UserDAO.UserRecord> users = userDAO.getAllUsers(currentRole);
            for (UserDAO.UserRecord user : users) {
                tableModel.addRow(new Object[]{
                        user.getUserId(),
                        user.getUsername(),
                        user.getRole().name(),
                        user.getFailedAttempts(),
                        user.getLockedUntil() == null ? "-" : user.getLockedUntil(),
                        user.getCreatedAt()
                });
            }
        } catch (SecurityException ex) {
            JOptionPane.showMessageDialog(this, "Access denied.", "Unauthorized", JOptionPane.ERROR_MESSAGE);
            dispose();
        }
    }

    private void handleCreateUser() {
        String username = usernameField.getText().trim();
        char[] password = passwordField.getPassword();
        char[] confirmPassword = confirmPasswordField.getPassword();
        Role selectedRole = (Role) createRoleCombo.getSelectedItem();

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
                JOptionPane.showMessageDialog(this, passwordError, "Validation Error", JOptionPane.ERROR_MESSAGE);
                passwordField.setText("");
                confirmPasswordField.setText("");
                return;
            }
            if (!Arrays.equals(password, confirmPassword)) {
                JOptionPane.showMessageDialog(this, "Passwords do not match.", "Validation Error", JOptionPane.ERROR_MESSAGE);
                passwordField.setText("");
                confirmPasswordField.setText("");
                return;
            }
            if (selectedRole == null) {
                JOptionPane.showMessageDialog(this, "Please select a role.", "Validation Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            boolean created = userDAO.createUser(username, password, selectedRole);
            passwordField.setText("");
            confirmPasswordField.setText("");
            if (created) {
                usernameField.setText("");
                JOptionPane.showMessageDialog(
                        this,
                        "User '" + username + "' created with role " + selectedRole + ".",
                        "Success",
                        JOptionPane.INFORMATION_MESSAGE
                );
                loadUsers();
            } else {
                JOptionPane.showMessageDialog(
                        this,
                        "Could not create user. Username may already exist.",
                        "Error",
                        JOptionPane.ERROR_MESSAGE
                );
            }
        } finally {
            PasswordUtil.clearChars(password);
            PasswordUtil.clearChars(confirmPassword);
        }
    }

    private void handleUpdateRole() {
        int selectedRow = userTable.getSelectedRow();
        if (selectedRow < 0) {
            JOptionPane.showMessageDialog(this, "Select a user from the table first.", "Info", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        String targetUsername = tableModel.getValueAt(selectedRow, 1).toString();
        Role newRole = (Role) updateRoleCombo.getSelectedItem();
        if (newRole == null) {
            return;
        }

        try {
            boolean updated = userDAO.updateUserRole(currentRole, targetUsername, newRole);
            if (updated) {
                if (targetUsername.equals(currentUsername) && !newRole.canManageUsers()) {
                    JOptionPane.showMessageDialog(
                            this,
                            "Your role was changed to " + newRole + ". Please sign in again.",
                            "Role Updated",
                            JOptionPane.INFORMATION_MESSAGE
                    );
                    if (onSelfDemoted != null) {
                        onSelfDemoted.run();
                    } else {
                        dispose();
                    }
                    return;
                }
                JOptionPane.showMessageDialog(
                        this,
                        "Updated role for '" + targetUsername + "' to " + newRole + ".",
                        "Success",
                        JOptionPane.INFORMATION_MESSAGE
                );
                loadUsers();
            } else {
                JOptionPane.showMessageDialog(
                        this,
                        "Could not update role. The last ADMIN account cannot be demoted.",
                        "Error",
                        JOptionPane.ERROR_MESSAGE
                );
            }
        } catch (SecurityException ex) {
            JOptionPane.showMessageDialog(this, "Access denied.", "Unauthorized", JOptionPane.ERROR_MESSAGE);
            dispose();
        }
    }
}
