-- V2: built-in permissions, roles and which role has which permission.
-- Replaces the Java seeding that used to run on every startup.
-- ON CONFLICT DO NOTHING: safe on the existing database, where these rows already exist.
-- To add a permission later, create a NEW migration (V3__..., V4__...); never edit this file.

INSERT INTO app_permission (name, description) VALUES
    ('student:read',               'Read students'),
    ('student:write',              'Create / delete students'),
    ('course:read',                'Read schools'),
    ('course:write',               'Create schools'),
    ('student_profile:read',       'Read any student profile'),
    ('student_profile:create',     'Create student profiles'),
    ('student_profile:update',     'Update any student profile'),
    ('student_profile:delete',     'Delete student profiles'),
    ('student_profile:read_own',   'Read only your own profile'),
    ('student_profile:update_own', 'Update only your own profile'),
    ('user:manage',                'Create / list / enable / disable staff logins')
ON CONFLICT (name) DO NOTHING;

INSERT INTO app_role (name, description) VALUES
    ('ADMIN',        'Full access'),
    ('ADMINTRAINEE', 'Read everything, update profiles'),
    ('STUDENT',      'Read, and manage own profile')
ON CONFLICT (name) DO NOTHING;

INSERT INTO role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM (VALUES
    ('ADMIN', 'student:read'), ('ADMIN', 'student:write'),
    ('ADMIN', 'course:read'), ('ADMIN', 'course:write'),
    ('ADMIN', 'student_profile:read'), ('ADMIN', 'student_profile:create'),
    ('ADMIN', 'student_profile:update'), ('ADMIN', 'student_profile:delete'),
    ('ADMIN', 'user:manage'),

    ('ADMINTRAINEE', 'student:read'), ('ADMINTRAINEE', 'course:read'),
    ('ADMINTRAINEE', 'student_profile:read'), ('ADMINTRAINEE', 'student_profile:update'),

    ('STUDENT', 'student:read'), ('STUDENT', 'course:read'),
    ('STUDENT', 'student_profile:read_own'), ('STUDENT', 'student_profile:update_own')
) AS mapping (role_name, permission_name)
JOIN app_role r       ON r.name = mapping.role_name
JOIN app_permission p ON p.name = mapping.permission_name
ON CONFLICT DO NOTHING;
