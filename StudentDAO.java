import java.sql.*;
import java.util.*;

public class StudentDAO {
    private static final String DEFAULT_URL = "jdbc:sqlite:attendance_system.db";
    private final String dbUrl;

    public StudentDAO() {
        this(DEFAULT_URL);
    }

    public StudentDAO(String dbUrl) {
        this.dbUrl = dbUrl;
        try { Class.forName("org.sqlite.JDBC"); }
        catch (ClassNotFoundException e) { e.printStackTrace(); }
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(dbUrl);
    }

    public void createTables() {
        String sqlStudents = "CREATE TABLE IF NOT EXISTS STUDENTS (" +
                "reg_no TEXT PRIMARY KEY, name TEXT NOT NULL);";
        String sqlAttendance = "CREATE TABLE IF NOT EXISTS ATTENDANCE_RECORDS (" +
                "record_id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "reg_no TEXT, date TEXT, period TEXT, subject TEXT, present INTEGER," +
                "UNIQUE(reg_no, date, period, subject)," +
                "FOREIGN KEY(reg_no) REFERENCES STUDENTS(reg_no));";
        try (Connection conn = connect(); Statement stmt = conn.createStatement()) {
            stmt.execute(sqlStudents);
            stmt.execute(sqlAttendance);
        } catch (SQLException e) { e.printStackTrace(); }
    }

    public boolean addStudent(Role actorRole, Student student) {
        if (actorRole == null || !actorRole.canAddStudent()) {
            throw new SecurityException("Access denied: ADMIN role required to add students.");
        }
        String sql = "INSERT INTO STUDENTS(reg_no, name) VALUES(?, ?)";
        try (Connection conn = connect(); PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, student.getRegNo());
            pstmt.setString(2, student.getName());
            pstmt.executeUpdate();
            return true;
        } catch (SQLException e) { return false; }
    }

    public List<Student> getAllStudents(Role actorRole) {
        if (actorRole == null || !actorRole.canViewAttendance()) {
            throw new SecurityException("Access denied: valid role required to view students.");
        }
        return getAllStudents();
    }

    public List<Student> getAllStudents() {
        List<Student> students = new ArrayList<>();
        String sql = "SELECT reg_no, name FROM STUDENTS ORDER BY reg_no ASC";
        try (Connection conn = connect(); Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next())
                students.add(new Student(rs.getString("reg_no"), rs.getString("name")));
        } catch (SQLException e) { e.printStackTrace(); }
        return students;
    }

    public void markAttendance(Role actorRole, String regNo, String date, String period, String subject, boolean present) {
        if (actorRole == null || !actorRole.canMarkAttendance()) {
            throw new SecurityException("Access denied: ADMIN or FACULTY role required to mark attendance.");
        }
        String sql = "INSERT OR REPLACE INTO ATTENDANCE_RECORDS(reg_no,date,period,subject,present) VALUES(?,?,?,?,?)";
        try (Connection conn = connect(); PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, regNo);
            pstmt.setString(2, date);
            pstmt.setString(3, period);
            pstmt.setString(4, subject);
            pstmt.setInt(5, present ? 1 : 0);
            pstmt.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    public Map<String, Double> getAttendanceBySubject(Role actorRole, String regNo) {
        if (actorRole == null || !actorRole.canViewAttendance()) {
            throw new SecurityException("Access denied: valid role required to view attendance.");
        }
        return getAttendanceBySubject(regNo);
    }

    public Map<String, Double> getAttendanceBySubject(String regNo) {
        Map<String, Double> attendance = new HashMap<>();
        String sql = "SELECT subject, COUNT(*) AS total, SUM(CASE WHEN present=1 THEN 1 ELSE 0 END) AS presentCount " +
                     "FROM ATTENDANCE_RECORDS WHERE reg_no=? GROUP BY subject";
        try (Connection conn = connect(); PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, regNo);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    String subject = rs.getString("subject");
                    int total = rs.getInt("total");
                    int present = rs.getInt("presentCount");
                    double percent = (total > 0) ? (present * 100.0 / total) : 0;
                    attendance.put(subject, percent);
                }
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return attendance;
    }

    public List<String> getAllSubjects(Role actorRole) {
        if (actorRole == null || !actorRole.canViewAttendance()) {
            throw new SecurityException("Access denied: valid role required to view subjects.");
        }
        return getAllSubjects();
    }

    public List<String> getAllSubjects() {
        List<String> subjects = new ArrayList<>();
        String sql = "SELECT DISTINCT subject FROM ATTENDANCE_RECORDS ORDER BY subject ASC";
        try (Connection conn = connect(); Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) subjects.add(rs.getString("subject"));
        } catch (SQLException e) { e.printStackTrace(); }
        return subjects;
    }
}
