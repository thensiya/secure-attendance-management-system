import javax.swing.*;
import javax.swing.table.*;
import java.awt.*;
import java.util.List;
import java.util.Map;

public class ViewAttendanceFrame extends JFrame {
    private StudentDAO dao;
    private JFrame parent;
    private Role role;

    public ViewAttendanceFrame(JFrame parent, StudentDAO dao, Role role){
        this.parent = parent; this.dao = dao; this.role = role;

        if (role == null || !role.canViewAttendance()) {
            JOptionPane.showMessageDialog(
                    parent,
                    "Access denied. Valid role required to view attendance.",
                    "Unauthorized",
                    JOptionPane.ERROR_MESSAGE
            );
            dispose();
            return;
        }

        setTitle("View Attendance");
        setSize(1000,500);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

        List<Student> students = dao.getAllStudents(role);
        List<String> subjects = dao.getAllSubjects(role);

        String[] columns = new String[2+subjects.size()+1];
        columns[0]="Reg No"; columns[1]="Name";
        for(int i=0;i<subjects.size();i++) columns[2+i]=subjects.get(i);
        columns[columns.length-1]="Total %";

        DefaultTableModel model = new DefaultTableModel(columns,0){
            @Override public boolean isCellEditable(int row,int column){return false;}
        };
        JTable table = new JTable(model);

        for(Student s:students){
            Object[] row = new Object[columns.length];
            row[0]=s.getRegNo(); row[1]=s.getName();
            Map<String,Double> att = dao.getAttendanceBySubject(role, s.getRegNo());
            double sum=0;
            for(int i=0;i<subjects.size();i++){
                double val = att.getOrDefault(subjects.get(i),0.0);
                row[2+i]=val; sum+=val;
            }
            row[columns.length-1]=subjects.size()>0?(sum/subjects.size()):0;
            model.addRow(row);
        }

        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer(){
            @Override
            public Component getTableCellRendererComponent(JTable table,Object value,boolean isSelected,boolean hasFocus,int row,int column){
                Component c = super.getTableCellRendererComponent(table,value,isSelected,hasFocus,row,column);
                if(column>=2){
                    double percent=0;
                    try{percent=Double.parseDouble(value.toString());}catch(Exception ex){}
                    if(percent>=75) c.setBackground(Color.GREEN);
                    else if(percent>=50) c.setBackground(Color.ORANGE);
                    else c.setBackground(Color.RED);
                }else c.setBackground(Color.WHITE);
                return c;
            }
        });

        add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel panel = new JPanel();
        JButton backBtn = new JButton("Back");
        backBtn.setBackground(new Color(220,20,60));
        backBtn.setForeground(Color.WHITE);
        backBtn.setFont(new Font("Segoe UI", Font.BOLD,14));
        backBtn.addActionListener(e->{this.dispose(); parent.setVisible(true);});
        panel.add(backBtn);
        add(panel, BorderLayout.SOUTH);

        setVisible(true);
    }
}
