-- RailConnect Multi-Database Initialization Script for PostgreSQL

CREATE DATABASE railconnect_user;
CREATE DATABASE railconnect_train_catalog;
CREATE DATABASE railconnect_booking;
CREATE DATABASE railconnect_payment;
CREATE DATABASE railconnect_notification;
CREATE DATABASE railconnect_feedback;
CREATE DATABASE railconnect_insight;

GRANT ALL PRIVILEGES ON DATABASE railconnect_user TO postgres;
GRANT ALL PRIVILEGES ON DATABASE railconnect_train_catalog TO postgres;
GRANT ALL PRIVILEGES ON DATABASE railconnect_booking TO postgres;
GRANT ALL PRIVILEGES ON DATABASE railconnect_payment TO postgres;
GRANT ALL PRIVILEGES ON DATABASE railconnect_notification TO postgres;
GRANT ALL PRIVILEGES ON DATABASE railconnect_feedback TO postgres;
GRANT ALL PRIVILEGES ON DATABASE railconnect_insight TO postgres;