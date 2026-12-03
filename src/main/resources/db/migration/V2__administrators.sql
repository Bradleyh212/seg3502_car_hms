CREATE TABLE administrators (
    email text PRIMARY KEY REFERENCES credentials(email)
);
