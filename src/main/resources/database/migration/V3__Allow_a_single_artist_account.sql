CREATE UNIQUE INDEX uk_user_accounts_single_artist ON user_accounts (role) WHERE role = 'ARTIST';
