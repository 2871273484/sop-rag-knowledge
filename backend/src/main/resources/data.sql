INSERT INTO "user" ("userName", "userAccount", "userRole", "userPassword")
VALUES ('管理员', 'admin', '1', '$2a$12$a.fh0JQOWkcNXijFT9OM.uvYPrlfoNwvsHXhEZ11ke50Hr7.BZEXS')
ON CONFLICT ("userAccount") DO NOTHING;

INSERT INTO "user" ("userName", "userAccount", "userRole", "jobRole", "userPassword")
VALUES ('普通用户', 'user01', '0', 'operator', '$2a$12$a.fh0JQOWkcNXijFT9OM.uvYPrlfoNwvsHXhEZ11ke50Hr7.BZEXS')
ON CONFLICT ("userAccount") DO NOTHING;

INSERT INTO "user" ("userName", "userAccount", "userRole", "jobRole", "userPassword")
VALUES ('人事专员', 'hr01', '0', 'hr', '$2a$12$a.fh0JQOWkcNXijFT9OM.uvYPrlfoNwvsHXhEZ11ke50Hr7.BZEXS')
ON CONFLICT ("userAccount") DO NOTHING;

UPDATE "user" SET "jobRole" = 'operator' WHERE "userAccount" = 'user01' AND ("jobRole" IS NULL OR "jobRole" = '');
