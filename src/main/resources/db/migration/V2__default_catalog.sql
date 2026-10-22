-- Starter chore catalog and reward shop (from the spec); parents can change them in the app.
INSERT INTO chore (title, emoji, points) VALUES
    ('Mit dem Hund Gassi gehen', '🐕', 10),
    ('Beim Kochen helfen', '🍳', 15),
    ('Tisch decken', '🍽️', 5),
    ('Spülmaschine ausräumen', '🧽', 5);

INSERT INTO reward (title, emoji, cost) VALUES
    ('30 Min. Fernsehen', '📺', 20),
    ('30 Min. Videospiele', '🎮', 25),
    ('Elternzeit: Brettspiel', '🎲', 15);
