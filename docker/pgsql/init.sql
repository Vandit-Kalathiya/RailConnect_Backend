-- RailConnect Multi-Database Initialization Script for PostgreSQL

CREATE DATABASE railconnect_users;
CREATE DATABASE railconnect_train_catalogs;
CREATE DATABASE railconnect_bookings;
CREATE DATABASE railconnect_payments;
CREATE DATABASE railconnect_notifications;
CREATE DATABASE railconnect_feedbacks;
CREATE DATABASE railconnect_insights;

GRANT ALL PRIVILEGES ON DATABASE railconnect_user TO postgres;
GRANT ALL PRIVILEGES ON DATABASE railconnect_train_catalog TO postgres;
GRANT ALL PRIVILEGES ON DATABASE railconnect_booking TO postgres;
GRANT ALL PRIVILEGES ON DATABASE railconnect_payment TO postgres;
GRANT ALL PRIVILEGES ON DATABASE railconnect_notification TO postgres;
GRANT ALL PRIVILEGES ON DATABASE railconnect_feedback TO postgres;
GRANT ALL PRIVILEGES ON DATABASE railconnect_insight TO postgres;