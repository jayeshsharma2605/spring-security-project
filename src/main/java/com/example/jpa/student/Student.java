package com.example.jpa.student;

import com.example.jpa.school.School;
import com.example.jpa.studentprofile.StudentProfile;
import com.example.jpa.user.AppUser;
import jakarta.persistence.*;

/**
 * A student record. Never returned as JSON directly: the API uses StudentResponse.
 */
@Entity
@Table(name = "student")
public class Student {

    @Id
    @GeneratedValue
    private Integer id;

    private String firstname;

    private String lastname;

    @Column(unique = true)
    private String email;

    private int age;

    // One student has one profile. The foreign key (student_id) lives in the student_profile table.
    @OneToOne(mappedBy = "student", cascade = CascadeType.ALL)
    private StudentProfile studentProfile;

    // Many students belong to one school. This adds a school_id column to the student table.
    @ManyToOne
    @JoinColumn(name = "school_id")
    private School school;

    // The login account of this student (app_user). Lets us check "is this MY profile?".
    // Optional: a student record can exist before a login is created for it.
    @OneToOne
    @JoinColumn(name = "user_id", unique = true)
    private AppUser user;

    public Student() {
    }

    public Student(String firstname, String lastname, String email) {
        this.firstname = firstname;
        this.lastname = lastname;
        this.email = email;
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public String getFirstname() { return firstname; }
    public void setFirstname(String firstname) { this.firstname = firstname; }

    public String getLastname() { return lastname; }
    public void setLastname(String lastname) { this.lastname = lastname; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public int getAge() { return age; }
    public void setAge(int age) { this.age = age; }

    public StudentProfile getStudentProfile() { return studentProfile; }
    public void setStudentProfile(StudentProfile studentProfile) { this.studentProfile = studentProfile; }

    public School getSchool() { return school; }
    public void setSchool(School school) { this.school = school; }

    public AppUser getUser() { return user; }
    public void setUser(AppUser user) { this.user = user; }
}
