INSERT INTO users(username, password, name, email) VALUES
('user1', '{noop}1234', 'User 1', 'user1@example.com'),
('user2', '{noop}1234', 'User 2', 'user2@example.com'),
('user3', '{noop}1234', 'User 3', 'user3@example.com'),
('admin', '{noop}1234', 'Admin', 'admin@example.com')
ON CONFLICT (username) DO NOTHING;