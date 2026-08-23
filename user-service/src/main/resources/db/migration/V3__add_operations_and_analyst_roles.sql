-- Migration V3: Seed Operational, Dispatch, Station Master, and Analyst Roles

INSERT INTO roles (id, name) VALUES
    ('role-operator-005', 'ROLE_OPERATOR'),
    ('role-dispatcher-006', 'ROLE_DISPATCHER'),
    ('role-station-master-007', 'ROLE_STATION_MASTER'),
    ('role-analyst-008', 'ROLE_ANALYST')
ON CONFLICT (name) DO NOTHING;
