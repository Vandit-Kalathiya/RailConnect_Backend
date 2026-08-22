-- RailConnect Multi-Database Initialization Script for PostgreSQL

CREATE DATABASE railconnect_users;
CREATE DATABASE railconnect_train_catalogs;
CREATE DATABASE railconnect_bookings;
CREATE DATABASE railconnect_payments;
CREATE DATABASE railconnect_notifications;
CREATE DATABASE railconnect_feedbacks;
CREATE DATABASE railconnect_insights;
CREATE DATABASE railconnect_simulations;

GRANT ALL PRIVILEGES ON DATABASE railconnect_users TO postgres;
GRANT ALL PRIVILEGES ON DATABASE railconnect_train_catalogs TO postgres;
GRANT ALL PRIVILEGES ON DATABASE railconnect_bookings TO postgres;
GRANT ALL PRIVILEGES ON DATABASE railconnect_payments TO postgres;
GRANT ALL PRIVILEGES ON DATABASE railconnect_notifications TO postgres;
GRANT ALL PRIVILEGES ON DATABASE railconnect_feedbacks TO postgres;
GRANT ALL PRIVILEGES ON DATABASE railconnect_insights TO postgres;
GRANT ALL PRIVILEGES ON DATABASE railconnect_simulations TO postgres;