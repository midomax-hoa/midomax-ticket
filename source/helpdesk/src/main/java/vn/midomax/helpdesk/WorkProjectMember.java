package vn.midomax.helpdesk;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Một người trong dự án. {@code handle} = phần trước @ của email, viết thường, như người phụ trách ở WorkReport. */
@Entity
@Table(name = "work_project_members")
public class WorkProjectMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "project_id", nullable = false)
    private Long projectId;

    @Column(nullable = false)
    private String handle;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR) // cột varchar, không phải kiểu ENUM của MySQL
    @Column(nullable = false, length = 20)
    private WorkProjectRole role;

    protected WorkProjectMember() {
    }

    WorkProjectMember(Long projectId, String handle, WorkProjectRole role) {
        this.projectId = projectId;
        this.handle = WorkReportPeopleNames.handleOf(handle);
        this.role = role;
    }

    public Long getId() { return id; }
    public Long getProjectId() { return projectId; }
    public String getHandle() { return handle; }
    public WorkProjectRole getRole() { return role; }
    public void setRole(WorkProjectRole role) { this.role = role; }
}
