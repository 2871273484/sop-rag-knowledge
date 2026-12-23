INSERT INTO "user" ("userName", "userAccount", "userRole", "userPassword")
VALUES ('管理员', 'admin', '1', 'c3c922734a9dbfab8a56518d7ea8a958')
ON CONFLICT ("userAccount") DO NOTHING;

INSERT INTO "user" ("userName", "userAccount", "userRole", "userPassword")
VALUES ('普通用户', 'user01', '0', 'c3c922734a9dbfab8a56518d7ea8a958')
ON CONFLICT ("userAccount") DO NOTHING;
