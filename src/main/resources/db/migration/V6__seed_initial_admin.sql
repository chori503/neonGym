-- Usuario administrador inicial, necesario para el primer ingreso al sistema.
-- Credenciales de PRUEBA documentadas en el README: admin / Admin123!
-- Contraseña almacenada con BCrypt (factor 10). Debe cambiarse tras el primer ingreso.
INSERT INTO users (username, password_hash, full_name, role, active)
VALUES ('admin', '$2a$10$9lWJQgun5HWgCZrIoQUOROzZWgZnpIakjAqB4zEA.HDcVQouMCFQi', 'Administrador del sistema', 'ADMIN', TRUE);
