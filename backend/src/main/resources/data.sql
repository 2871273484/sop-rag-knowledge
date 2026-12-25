INSERT INTO "user" ("userName", "userAccount", "userRole", "userPassword")
VALUES ('管理员', 'admin', '1', '$2a$12$a.fh0JQOWkcNXijFT9OM.uvYPrlfoNwvsHXhEZ11ke50Hr7.BZEXS')
ON CONFLICT ("userAccount") DO NOTHING;

INSERT INTO "user" ("userName", "userAccount", "userRole", "userPassword")
VALUES ('普通用户', 'user01', '0', '$2a$12$a.fh0JQOWkcNXijFT9OM.uvYPrlfoNwvsHXhEZ11ke50Hr7.BZEXS')
ON CONFLICT ("userAccount") DO NOTHING;
