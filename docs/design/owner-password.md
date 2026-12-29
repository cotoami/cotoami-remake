# Owner password setup and storage

**Status** — Implemented in Cotoami Desktop. Verified with the
macOS Keychain. Native Windows and Linux checks, opening copies on a second
machine, and manual UI inspection are still pending.

Let users create, reopen, and copy a local database without choosing an owner
password. Ask for one only when the user first needs to save a connection
password, either during registration or when adding a password to an existing
connection. The local node profile lets users change an existing password.

The owner password authenticates the owner and protects saved connection
passwords. It does not encrypt the entire database. Once set, it is required
to open a copy in Cotoami without a saved credential. Anyone with direct
access to the SQLite file can still read unencrypted content.

## Behavior

| Action | Previous behavior | Implemented behavior |
| --- | --- | --- |
| Create a database | Generate and display a password | Leave it unset |
| Open an unprotected database in another environment | Generate and display a password | Leave it unset |
| Open a protected database in another environment | Prompt for the password | Keep the existing prompt |
| Connect or reconnect anonymously | Assume an owner password exists | Skip owner password lookup |
| Register the first authenticated server locally | Assume an owner password exists | Ask the user to set one if needed |
| Register an authenticated server while operating as a parent | Assume an owner password exists | Have the parent check its own configuration |
| Register subsequent authenticated servers | Reuse the owner password | Keep this behavior |
| View the local profile without an owner password | Assume an owner password exists | Hide the entire owner password field |
| Change an existing password from the local profile | Generate a replacement | Show only **Change** and let the user choose the replacement |

Existing databases retain their passwords, including automatically generated
ones. Only owner password generation changes. The protocol for rotating a
server's initial connection password stays in place.

## Registration flow

[ModalIncorporate](../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/modals/ModalIncorporate.scala)
uses `connect` to preview a server and `incorporate` to register it. Check for
an owner password **after the user confirms registration**. A failed preview
or a decision to leave the preview should never trigger setup.

```mermaid
flowchart TD
    A[Enter server URL and optional password] --> B[connect]
    B --> C{Connected?}
    C -- No --> D[Show connection error]
    C -- Yes --> E[Preview server]
    E --> F[Confirm registration]
    F --> G{Connection password supplied?}
    G -- No --> K[incorporate on the active node]
    G -- Yes --> M{Operating locally?}
    M -- Yes --> H{Local owner password set?}
    H -- Yes --> K
    H -- No --> I[ModalSetOwnerPassword]
    I -- Cancel --> E
    I -- Success --> K
    M -- No --> R[Request registration on the parent]
    R --> S{Parent owner password set?}
    S -- No --> U[Stop and explain where to set it]
    S -- Yes --> T[Register on the parent]
    T --> L[Done]
    K --> L
```

### Which node owns the credentials?

[OperatingAs](../../cotoami_desktop/tauri/src/commands.rs) identifies the node
that will store the connection details. This can be a parent node. The server
being added is a separate participant. Apply the same rules when adding a
password to an existing anonymous connection.

- **Local operation.** Check `nodes.selfId.exists(nodes.isLocal)` before using
  `DatabaseInfo.has_owner_password`. Complete setup in the database and
  `NodeState` before calling `add_server`. If saving to the OS credential
  store fails, resume after the user acknowledges the warning.
- **Remote operation.** Let the parent validate its own credentials. If it
  lacks an owner password, stop and show “Set an owner password on the parent
  node you’re operating as, then try again.” Never open local setup, retrieve
  the parent's owner password, or store it on the local machine.
- **Switching nodes.** Wait until the active node is known. Retain the node
  ID from the preview and check it again before submitting or resuming.
  If it changed, stop and repeat the preview.

## User interface

`ModalSetOwnerPassword.scala` handles both setup and changes. Only initial
setup explains why the password is needed and when Cotoami will ask for it.
Each input has its own visibility toggle inside its right edge.

```text
Set an owner password                                      ×

Set an owner password to protect the passwords you use to
connect to remote nodes.

Once you set it, you’ll also need to enter it when you open
a copy of this database in another environment.

Owner password
[                                               👁 ]
Confirm owner password
[                                               👁 ]

                              [Cancel] [Set and continue]
```

Reject empty input and require an exact match. Allow users to show or hide
the input and prevent duplicate submissions. Cancel returns to the caller
without changing the password or registering a server.

Show the owner password field only when `isSelf && isLocal && hasOwnerPassword`.
The row contains the field name and a **Change** button. Omit the status label.
This keeps setup tied to saving connection passwords and avoids suggesting
that setting a password encrypts the database.

The change dialog opens directly with **New owner password** and **Confirm
new owner password**. Omit both setup paragraphs. **Change** saves the new
password and returns to the profile. Only initial setup resumes the pending
connection operation.

### Frontend changes

Paths are relative to the [Scala UI](../../cotoami_desktop/ui/src/main/scala/cotoami).

| File | Change |
| --- | --- |
| `subparts/modals/ModalSetOwnerPassword.scala` | Implement the shared dialog and its completion and cancellation behavior |
| `subparts/Modal.scala` | Register the dialog and remove `NewPassword.forOwner`. Keep `Modal.NewPassword` for client passwords |
| `subparts/modals/ModalIncorporate.scala` | Check the active node and resume registration once |
| `subparts/modeless/FieldOwnerPassword.scala` | Show Change only for a configured local owner password |
| `backend/DatabaseInfo.scala` | Expose the local flag and the password command |
| `Main.scala` | Remove the generated owner password dialog on database open |
| `i18n/Text.scala` and locale files | Add the new messages and remove obsolete owner-only strings |

### Japanese i18n resources (ja)

Use the following Japanese copy in [ja.scala](../../cotoami_desktop/ui/src/main/scala/cotoami/i18n/text/ja.scala).
The labels below identify the UI contexts. Preserve paragraph breaks in the
messages and reuse existing localized labels where available.

**Initial setup during registration**

```text
オーナーパスワードの設定                          ×

リモートノードへの接続パスワードを保護するため、オーナーパスワードを設定する必要があります。

一度設定すると、このデータベースを別の環境にコピーして開く際にも、オーナーパスワードの入力が必要になります。

オーナーパスワード
[                                         👁 ]

オーナーパスワード（確認）
[                                         👁 ]

                     [キャンセル] [設定して続行]
```

**Local profile when a password is set**

```text
オーナーパスワード    [変更]
```

**Change from the local profile**

```text
オーナーパスワードの変更                          ×

新しいオーナーパスワード
[                                         👁 ]

新しいオーナーパスワード（確認）
[                                         👁 ]

                            [キャンセル] [変更]
```

**Missing owner password on the parent**

> 操作中の親ノードでオーナーパスワードを設定してから、もう一度お試しください。

**Credential store warning**

> オーナーパスワードをキーチェーンに保存できませんでした。
>
> 次回このデータベースを開く際に、オーナーパスワードの入力が必要になります。忘れないように安全な場所に保管してください。

## Backend changes

### Database lifecycle and password API

Remove automatic generation from `create_database` and `open_database` in
[db.rs](../../cotoami_desktop/tauri/src/commands/db.rs). Keep authentication
for protected databases. [Node initialization](../../cotoami_node/crates/node/src/state/internal/init.rs)
already supports an unset password. No database schema change is needed.

Replace `DatabaseInfo.new_owner_password: Option<String>` with
`has_owner_password: bool`. Derive it from the local database even when the
initial dataset comes from a parent. Update the UI flag after successful setup.

Refactor `generate_owner_password` in [state.rs](../../cotoami_node/crates/node/src/state.rs)
to accept a user-selected password. The Node API is shown below.

```rust
pub async fn set_owner_password(
    &self,
    new_password: String,
    current_password: Option<String>,
) -> Result<()>
```

Use [set_owner_password_if_none and change_owner_password](../../cotoami_node/crates/db/src/db/transactions/nodes/local.rs).
The desktop caller gets the current password from `NodeState` when changing
it. The user need not re-enter it. Rename the Tauri command from
`new_owner_password` to `set_owner_password` and update its registration and
permissions. Reject the command when `OperatingAs::operating_remote()` is
true, before touching the database or credential store.

### Anonymous connections

[ServerConnection::try_connect](../../cotoami_node/crates/node/src/state/server_conn.rs)
sends an anonymous request when no encrypted password is stored. Otherwise,
it reads the latest ciphertext from the database before decrypting it with
the owner password, so existing connections survive password changes.

### Validate before registration or update

In [servers.rs](../../cotoami_node/crates/node/src/state/service/nodes/servers.rs),
check that the active node can obtain its owner password from `NodeState`
after input validation and before any side effects. Enforce this for local,
remote, and direct API calls.

| Operation | Condition | Check before |
| --- | --- | --- |
| `add_server` | `input.password.is_some()` | Generating a replacement connection password or calling `log_into_server`, which can invalidate the initial password |
| `edit_server` | `values.password.is_some()` | Changing `disabled`, saving a password, or reconnecting |

Return a distinct missing-owner-password error. Leave the database, remote
credentials, and connection state untouched, including when an edit supplies
both `disabled` and `password`. Distinguish this error from failed server
authentication in the UI. Skip this check for anonymous registration and
edits that supply no password.

## Credential storage and migration

The database stores the owner password hash and encrypted connection
passwords. The OS credential store enables automatic authentication on the
same machine. Keep the plaintext owner password in memory while the database
is open. Never return a stored password to the UI or include it in debug
output, logs, or error messages.

### Desktop integration

- Tauri uses [keyring 4.2](https://docs.rs/keyring/4.2.0/keyring/v1/index.html)
  with the default `v1` feature for Keychain Services on macOS, Credential
  Manager on Windows, and Secret Service on Linux.
- Wrap read, write, and delete operations in a testable desktop module. Run
  synchronous calls on a blocking thread. Keep platform dependencies out of
  the shared Node library and CLI.
- Use a stable service name derived from the application identifier and
  credential purpose. Use the local node UUID as the account name so renaming
  a node or moving a database does not change the lookup key.
- In [config.rs](../../cotoami_desktop/tauri/src/config.rs), separate the
  persisted settings from the runtime `NodeConfig`. Omit `owner_password`
  from the new file format. Never write a newly entered password to TOML.

### First launch after upgrade

Before opening a database, Tauri automatically migrates **all nodes** in the
existing `configs.toml`. Users need not open individual databases, start a
migration, or re-enter generated passwords.

1. Check for legacy `owner_password` fields at startup. Skip migration on a
   fresh install or after successful migration. Read plaintext only through
   the legacy reader.
2. Before ordinary settings writes, save each existing password under its
   node UUID and verify it by reading it back. Preserve the original value
   without requiring a reset. If a credential already exists with a different
   value, defer the decision until the target database can authenticate it.
3. Once all entries are verified, write settings without secrets to a
   temporary file in the same directory and atomically replace the original.
4. On failure, retain the original file. Prevent ordinary settings writes
   from discarding pending credentials. Tell the user that plaintext remains
   in the old file and retry automatically on the next launch. Do not create
   another plaintext backup.

### Opening a database

1. Check the database's own password state. If unset, open it without looking
   up credentials for that database.
2. Otherwise, try the OS credential for the node UUID. Distinguish a missing
   entry, a locked store, denied access, an unavailable service, and a rejected
   password. On success, open the database.
3. If the store cannot supply a valid password, try the **same UUID's pending
   legacy password** before prompting. On success, keep the authenticated
   value in `NodeState` and open the database. Successful authentication alone
   does not complete migration.
4. Prompt only when neither source supplies a valid password. Use the same
   prompt on a new machine. Report unrelated database errors directly.
5. Save a manually entered value only after successful authentication. Move
   the current pre-authentication save in `open_database` accordingly.
   If saving fails, warn that the password will be needed again. Continue
   using the in-memory value.

### Setting or changing a password

Serialize changes per node. A change succeeds once the database and
`NodeState` have been updated. No temporary credential store entry is needed.

1. For a change, obtain the current password from `NodeState` without reading
   the OS store. Save the new hash and re-encrypt all saved connection
   passwords in the same database transaction. On database failure, leave
   runtime and stored credentials intact and display the error in the dialog.
2. Update `NodeConfig.owner_password` in `NodeState` and attempt to write
   directly to the node's usual OS credential entry.
3. Return the storage outcome separately from the success of the password
   operation. If the write fails, keep the new plaintext only in memory,
   update the UI flag, and show the warning below. Do not roll back the
   database. Release in-memory references on database close or app exit.
4. After acknowledgment, resume registration or return to the profile.
   Existing connections can reconnect using the in-memory password. If the
   app exits after the database update or the store retains an old value,
   use the normal open flow to accept the new password and retry storage.

> We couldn’t save your owner password to the system credential store.
>
> You’ll need to enter it the next time you open this database. Keep it in a safe place.

This recovery path assumes the user chose the password. Preserve legacy
generated passwords until migration succeeds because users may not know them.

## Verification checklist

Checked items passed the following checks on macOS.

- [UI tests](../../cotoami_desktop/ui/src/test/scala/cotoami/subparts/OwnerPasswordSpec.scala)
  exercise modal state, emitted commands, cancellation, and parent guidance.
  The registration command is checked separately from the network operation.
- [Node tests](../../cotoami_node/crates/node/tests/owner_password_test.rs)
  use database copies and local HTTP and WebSocket connections between nodes.
- [Migration tests](../../cotoami_desktop/tauri/src/config.rs) and
  [credential tests](../../cotoami_desktop/tauri/src/credentials.rs) use test
  stores. A separate temporary Tauri harness ran the database commands in
  fresh processes with isolated settings and the real macOS Keychain.
  It exited immediately after a database commit, before saving the new
  password, then tested manual recovery and the next automatic open.
- A second temporary harness simulated locked, denied, and unavailable
  stores and a remote operating node. These checks did not change the
  system Keychain access policy. The temporary harnesses are not part of
  the automated test suite.

### Database and UI

- [x] Create a database without a password, restart, and open a local copy without a credential.
- [ ] Open the unprotected copy on a second machine.
- [x] Connect and reconnect anonymously without an owner password.
- [x] Failed previews and abandoned previews never open setup.
- [x] First authenticated registration prompts when needed. Cancel leaves the server unregistered. Success resumes once. Later registrations skip setup.
- [x] Set a user-selected password and open a local copy after a change. Only the new password works.
- [ ] Set the password during registration, change it from the profile, and open the protected copy on a second machine.
- [x] Setup and change reject mismatched confirmation and preserve state on cancel.
- [x] Hide the profile field until a password is set. Show only Change for a configured local node.
- [x] Use new password labels and omit both setup paragraphs when changing the password.
- [x] Existing servers reconnect after an owner password change.
- [x] Existing databases with generated passwords remain usable.
- [x] An unset password cannot grant remote owner access.

### Server operations and node switching

- [x] Direct authenticated `add_server` without an owner password returns the dedicated error, sends zero login requests, and leaves the database unchanged.
- [x] Test both local and remote registration with the password configured and anonymous registration without one.
- [x] Under the same missing-password condition, editing `disabled` and `password` together preserves both values and connection state without reconnecting.
- [x] A `disabled`-only edit passes the precheck. With an owner password, local and remote password updates succeed.
- [x] A configured parent can register a server even if the local password is unset. No local dialog appears.
- [x] An unconfigured parent rejects authenticated registration and updates without side effects even if the local password is set. Show guidance and allow anonymous registration.
- [x] While operating remotely, hide profile actions and reject direct setup commands without changing the local database or credential store.
- [x] Switching nodes during preview or setup never resumes registration on a different node.

### Credential store and migration

- [x] Test setup, restart, change, and automatic authentication after another restart with macOS Keychain.
- [ ] Repeat the restart and change test with Windows Credential Manager.
- [ ] Repeat the restart and change test with Linux Secret Service.
- [x] An unprotected database opens even when the store is unavailable.
- [x] First launch migrates multiple nodes before opening a database without prompting. Subsequent launches skip completed migration and leave entries unchanged.
- [x] Partial failure preserves pending credentials. Restart retries automatically.
- [x] When the store is unavailable or contains an outdated value, a valid pending password opens the database without prompting. Migration completes after recovery.
- [x] Only prompt when both sources fail. Never try another UUID's password or overwrite a valid credential after failed authentication.
- [x] With a locked store, denied access, or service outage, manual entry works without plaintext persistence.
- [x] Setup and changes work during an outage. After the warning, registration and reconnection work in memory.
- [x] Database update failure preserves runtime and stored values and prevents registration from resuming.
- [x] Simulate exit after database commit and a stale OS credential. Manual entry of the new password restores automatic authentication once storage recovers.
- [x] After migration, no test password appears in `configs.toml`, captured tracing output, or serialized command errors.
