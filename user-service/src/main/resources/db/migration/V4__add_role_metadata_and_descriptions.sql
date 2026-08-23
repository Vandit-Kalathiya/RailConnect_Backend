-- Migration V4: Add Role Metadata, Descriptions, Hierarchy Levels, and System Flags

ALTER TABLE roles ADD COLUMN IF NOT EXISTS description TEXT;
ALTER TABLE roles ADD COLUMN IF NOT EXISTS hierarchy_level INT DEFAULT 0 NOT NULL;
ALTER TABLE roles ADD COLUMN IF NOT EXISTS is_system_role BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE roles ADD COLUMN IF NOT EXISTS created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL;

-- Update existing roles with metadata
UPDATE roles SET
    description = 'Standard passenger and customer role with train search, booking, and profile access',
    hierarchy_level = 0,
    is_system_role = TRUE
WHERE name = 'ROLE_USER';

UPDATE roles SET
    description = 'Business analyst with operations analytics, OTP dashboards, and ML delay model access',
    hierarchy_level = 1,
    is_system_role = TRUE
WHERE name = 'ROLE_ANALYST';

UPDATE roles SET
    description = 'Customer support agent with passenger booking lookup, refund processing, and feedback moderation',
    hierarchy_level = 1,
    is_system_role = TRUE
WHERE name = 'ROLE_SUPPORT';

UPDATE roles SET
    description = 'Station master with platform assignment, station directory updates, and live display board control',
    hierarchy_level = 2,
    is_system_role = TRUE
WHERE name = 'ROLE_STATION_MASTER';

UPDATE roles SET
    description = 'Railway train dispatcher with manual holds, platform reassignments, priority changes, and live delay injections',
    hierarchy_level = 3,
    is_system_role = TRUE
WHERE name = 'ROLE_DISPATCHER';

UPDATE roles SET
    description = 'Train operations manager with simulation lifecycle management, train generation, and timetable controls',
    hierarchy_level = 3,
    is_system_role = TRUE
WHERE name = 'ROLE_OPERATOR';

UPDATE roles SET
    description = 'Superuser system administrator with full unrestricted authority across all microservices and user management',
    hierarchy_level = 4,
    is_system_role = TRUE
WHERE name = 'ROLE_ADMIN';

UPDATE roles SET
    description = 'Automated internal system service role for microservice-to-microservice communication and event workers',
    hierarchy_level = 5,
    is_system_role = TRUE
WHERE name = 'ROLE_SYSTEM';

-- Index for ordering roles by hierarchy
CREATE INDEX IF NOT EXISTS idx_roles_hierarchy_level ON roles(hierarchy_level);
