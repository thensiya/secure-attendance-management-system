import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

public class AttendanceApp {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            StudentDAO dao = new StudentDAO();
            dao.createTables();

            UserDAO userDAO = new UserDAO();
            userDAO.createUsersTable();

            new LoginFrame(dao, userDAO);
        });
    }

    public static void showMainMenu(StudentDAO dao, UserDAO userDAO, String username, Role role) {
        if (role == null) {
            new LoginFrame(dao, userDAO);
            return;
        }

        JFrame frame = new JFrame("Attendance System - " + username + " (" + role + ")");
        frame.setSize(400, 380);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setLocationRelativeTo(null);
        frame.setLayout(new GridLayout(6, 1, 10, 10));

        List<JFrame> openFrames = new ArrayList<>();

        Runnable logoutAction = () -> {
            for (JFrame child : openFrames) {
                if (child.isDisplayable()) {
                    child.dispose();
                }
            }
            frame.dispose();
            new LoginFrame(dao, userDAO);
        };

        JButton addStudentBtn = new JButton("Add Student");
        addStudentBtn.setEnabled(role.canAddStudent());
        addStudentBtn.addActionListener(e -> openFrames.add(new AddStudentFrame(frame, dao, role)));

        JButton markAttendanceBtn = new JButton("Mark Attendance");
        markAttendanceBtn.setEnabled(role.canMarkAttendance());
        markAttendanceBtn.addActionListener(e -> openFrames.add(new MarkAttendanceFrame(frame, dao, role)));

        JButton viewAttendanceBtn = new JButton("View Attendance");
        viewAttendanceBtn.setEnabled(role.canViewAttendance());
        viewAttendanceBtn.addActionListener(e -> openFrames.add(new ViewAttendanceFrame(frame, dao, role)));

        JButton manageUsersBtn = new JButton("Manage Users");
        manageUsersBtn.setEnabled(role.canManageUsers());
        manageUsersBtn.addActionListener(e -> openFrames.add(
                new UserManagementFrame(frame, userDAO, username, role, logoutAction)));

        JButton logoutBtn = new JButton("Logout");
        logoutBtn.addActionListener(e -> logoutAction.run());

        JButton exitBtn = new JButton("Exit");
        exitBtn.addActionListener(e -> System.exit(0));

        frame.add(addStudentBtn);
        frame.add(markAttendanceBtn);
        frame.add(viewAttendanceBtn);
        frame.add(manageUsersBtn);
        frame.add(logoutBtn);
        frame.add(exitBtn);

        frame.setVisible(true);
    }
}
