import javax.swing.*;
import java.awt.*;
import java.awt.event.*;

public class AddStudentFrame extends JFrame implements ActionListener {
    private JTextField regNoField, nameField;
    private JButton addBtn, backBtn;
    private StudentDAO dao;
    private JFrame parent;
    private Role role;

    public AddStudentFrame(JFrame parent, StudentDAO dao, Role role) {
        this.dao = dao;
        this.parent = parent;
        this.role = role;

        if (role == null || !role.canAddStudent()) {
            JOptionPane.showMessageDialog(
                    parent,
                    "Access denied. Only ADMIN can add students.",
                    "Unauthorized",
                    JOptionPane.ERROR_MESSAGE
            );
            dispose();
            return;
        }

        setTitle("Add Student");
        setSize(400, 250);
        setLayout(new GridLayout(3, 2, 10, 10));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

        add(new JLabel("Registration No:"));
        regNoField = new JTextField();
        add(regNoField);

        add(new JLabel("Student Name:"));
        nameField = new JTextField();
        add(nameField);

        addBtn = new JButton("Add");
        addBtn.addActionListener(this);
        add(addBtn);

        backBtn = new JButton("Back");
        backBtn.addActionListener(this);
        add(backBtn);

        setVisible(true);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        if (e.getSource() == addBtn) {
            String reg = regNoField.getText().trim();
            String name = nameField.getText().trim();
            if (reg.isEmpty() || name.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Fill all fields");
                return;
            }
            if (role == null || !role.canAddStudent()) {
                JOptionPane.showMessageDialog(this, "Access denied.", "Unauthorized", JOptionPane.ERROR_MESSAGE);
                dispose();
                return;
            }
            boolean success = dao.addStudent(role, new Student(reg, name));
            if (success) {
                JOptionPane.showMessageDialog(this, "Student added!");
                regNoField.setText("");
                nameField.setText("");
            } else JOptionPane.showMessageDialog(this, "Error: Duplicate or DB issue");
        } else if (e.getSource() == backBtn) {
            this.dispose();
            parent.setVisible(true);
        }
    }
}
