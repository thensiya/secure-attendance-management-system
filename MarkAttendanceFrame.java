import javax.swing.*;
import java.awt.*;
import java.time.LocalDate;
import java.util.List;

public class MarkAttendanceFrame extends JFrame {
    private StudentDAO dao;
    private JFrame parent;
    private Role role;
    private JTextField periodField, subjectField, dateField;
    private JCheckBox[] checkBoxes;
    private List<Student> students;

    public MarkAttendanceFrame(JFrame parent, StudentDAO dao, Role role) {
        this.parent = parent;
        this.dao = dao;
        this.role = role;

        if (role == null || !role.canMarkAttendance()) {
            JOptionPane.showMessageDialog(
                    parent,
                    "Access denied. Only ADMIN or FACULTY can mark attendance.",
                    "Unauthorized",
                    JOptionPane.ERROR_MESSAGE
            );
            dispose();
            return;
        }

        setTitle("Mark Attendance");
        setSize(600, 600);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLayout(new BorderLayout(10,10));
        getContentPane().setBackground(new Color(240, 248, 255));

        JPanel topPanel = new JPanel(new GridLayout(1,6,10,10));
        topPanel.setBackground(new Color(240, 248, 255));
        topPanel.add(new JLabel("Period No:"));
        periodField = new JTextField(); topPanel.add(periodField);
        topPanel.add(new JLabel("Subject:"));
        subjectField = new JTextField(); topPanel.add(subjectField);
        topPanel.add(new JLabel("Date:"));
        dateField = new JTextField(LocalDate.now().toString());
        dateField.setEditable(false); topPanel.add(dateField);
        add(topPanel, BorderLayout.NORTH);

        students = dao.getAllStudents(role);
        JPanel tablePanel = new JPanel(new GridLayout(students.size(),1,5,5));
        checkBoxes = new JCheckBox[students.size()];
        for(int i=0;i<students.size();i++){
            checkBoxes[i] = new JCheckBox(students.get(i).getName());
            checkBoxes[i].setBackground(Color.WHITE);
            tablePanel.add(checkBoxes[i]);
        }
        add(new JScrollPane(tablePanel), BorderLayout.CENTER);

        JPanel buttonPanel = new JPanel();
        JButton markBtn = new JButton("Mark Attendance");
        styleButton(markBtn, new Color(70,130,180));
        JButton backBtn = new JButton("Back");
        styleButton(backBtn, new Color(220,20,60));
        buttonPanel.add(markBtn); buttonPanel.add(backBtn);
        add(buttonPanel, BorderLayout.SOUTH);

        markBtn.addActionListener(e -> markAttendance());
        backBtn.addActionListener(e -> { this.dispose(); parent.setVisible(true); });

        setVisible(true);
    }

    private void markAttendance() {
        String period = periodField.getText().trim();
        String subject = subjectField.getText().trim();
        String date = dateField.getText().trim();
        if(period.isEmpty()||subject.isEmpty()){
            JOptionPane.showMessageDialog(this,"Period and Subject required!","Error",JOptionPane.ERROR_MESSAGE);
            return;
        }
        if (role == null || !role.canMarkAttendance()) {
            JOptionPane.showMessageDialog(this, "Access denied.", "Unauthorized", JOptionPane.ERROR_MESSAGE);
            dispose();
            return;
        }
        for(int i=0;i<students.size();i++){
            dao.markAttendance(role, students.get(i).getRegNo(), date, period, subject, checkBoxes[i].isSelected());
        }
        JOptionPane.showMessageDialog(this,"Attendance marked successfully!");
    }

    private void styleButton(JButton btn, Color bg){
        btn.setBackground(bg); btn.setForeground(Color.WHITE);
        btn.setFont(new Font("Segoe UI", Font.BOLD, 14));
    }
}
