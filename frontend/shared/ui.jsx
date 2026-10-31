import { useEffect, useState } from 'preact/hooks';

import { ApiError, api, claims, login, logout, takeLogoutNotice } from './api.js';
import { navigate, useLoad, useSubmit } from './hooks.js';

// Building blocks shared by the client and the master console. Forms deliberately skip client-side
// validation (no required/minlength): every rule is the backend's, and its messages are shown as they come.

// ---- forms ----

// values + field(name) props for <Field>/<input>.
export function useFields(initial) {
	const [values, setValues] = useState(initial);
	const field = (name) => ({
		name,
		value: values[name],
		onInput: (e) => setValues((current) => ({ ...current, [name]: e.currentTarget.value })),
	});
	return [values, field, setValues];
}

// icon: an element drawn inside the input, at its right end (e.g. PasswordField's eye).
export function Field({ label, error, hint, icon, ...input }) {
	const control = <input {...input} aria-invalid={error ? 'true' : undefined} />;
	return (
		<label class="field">
			<span class="field-label">{label}</span>
			{icon ? <span class="with-icon">{control}{icon}</span> : control}
			{error && <small class="field-error">{error}</small>}
			{hint && !error && <small class="muted">{hint}</small>}
		</label>
	);
}

// A password input with the usual eye icon inside it: click to see what was typed, click again to hide it.
export function PasswordField(props) {
	const [visible, setVisible] = useState(false);
	const label = visible ? 'Hide password' : 'Show password';
	const toggle = (
		<button type="button" class="icon-button" aria-label={label} title={label} aria-pressed={visible}
			onClick={() => setVisible(!visible)}>
			{visible ? <EyeOffIcon /> : <EyeIcon />}
		</button>
	);
	return <Field {...props} type={visible ? 'text' : 'password'} icon={toggle} />;
}

// A 24×24 line icon drawn in the current text color; children are its SVG shapes.
export const Icon = ({ children }) => (
	<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"
		stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
		{children}
	</svg>
);

const EyeIcon = () => (
	<Icon>
		<path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z" />
		<circle cx="12" cy="12" r="3" />
	</Icon>
);

const EyeOffIcon = () => (
	<Icon>
		<path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94" />
		<path d="M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19" />
		<path d="M14.12 14.12a3 3 0 1 1-4.24-4.24" />
		<line x1="1" y1="1" x2="23" y2="23" />
	</Icon>
);

export function ErrorBanner({ error }) {
	return error ? <div class="banner error" role="alert">{error.message}</div> : null;
}

export function Banner({ kind = 'info', children }) {
	return children ? <div class={`banner ${kind}`}>{children}</div> : null;
}

// A dialog over the page: closed by its × button, Escape or a click on the dimmed background.
export function Modal({ title, onClose, wide = false, children }) {
	useEffect(() => {
		const onKey = (e) => {
			if (e.key === 'Escape') onClose();
		};
		addEventListener('keydown', onKey);
		return () => removeEventListener('keydown', onKey);
	}, [onClose]);
	return (
		<div class="modal-backdrop" onClick={(e) => e.target === e.currentTarget && onClose()}>
			<div class={`modal card${wide ? ' wide' : ''}`} role="dialog" aria-modal="true" aria-label={title}>
				<div class="modal-head">
					<h2>{title}</h2>
					<button type="button" class="close" aria-label="Close" title="Close" onClick={onClose}>×</button>
				</div>
				{children}
			</div>
		</div>
	);
}

// ---- layout ----

export function Shell({ appName, nav, me, children }) {
	const expiresAt = new Date(claims().exp * 1000).toLocaleTimeString();
	return (
		<>
			<header class="topbar">
				<a class="brand" href="#/">{appName}</a>
				<nav>
					{nav.map(({ href, label, active }) => <a href={href} class={active ? 'active' : ''}>{label}</a>)}
				</nav>
				<div class="who">
					<a href="#/profile">{me.username}</a>
					<RoleBadge role={me.role} />
					{me.organization && <span class="muted">{me.organization.name}</span>}
					<span class="muted small" title="The access token expires at this time">session until {expiresAt}</span>
					<button class="link" onClick={() => logout()}>Log out</button>
				</div>
			</header>
			<main class="content">{children}</main>
		</>
	);
}

export function Page({ title, back, children }) {
	return (
		<section>
			{back && <a class="back" href={back.href}>← {back.label}</a>}
			<h1>{title}</h1>
			{children}
		</section>
	);
}

export function RoleBadge({ role }) {
	return <span class={`badge role-${role.toLowerCase()}`}>{role.replace('_', ' ')}</span>;
}

export const Loading = () => <p class="muted">Loading…</p>;

export const NotFound = () => <Page title="Page not found"><p><a href="#/">Go to the start page</a></p></Page>;

// Waits for a useLoad() result: shows its error, a loading line, or the content.
export function Loaded({ result, children }) {
	if (result.error) return <ErrorBanner error={result.error} />;
	return result.data === null ? <Loading /> : children(result.data);
}

// ---- login ----

export function LoginPage({ appName, subtitle, allowedRoles, wrongRoleMessage }) {
	const [notice] = useState(takeLogoutNotice);
	const [values, field] = useFields({ username: '', password: '' });
	const { error, busy, run } = useSubmit();
	const submit = (e) => {
		e.preventDefault();
		run(async () => {
			await login(values.username, values.password, { allowedRoles, wrongRoleMessage });
			navigate('/');
		});
	};
	return (
		<main class="login">
			<form class="card" onSubmit={submit}>
				<h1>{appName}</h1>
				<p class="muted">{subtitle}</p>
				<Banner kind="warning">{notice}</Banner>
				<ErrorBanner error={error} />
				<Field label="Username" autoComplete="username" autoFocus {...field('username')}
					error={error?.fieldErrors.username} />
				<PasswordField label="Password" autoComplete="current-password" {...field('password')}
					error={error?.fieldErrors.password} />
				<button disabled={busy}>{busy ? 'Logging in…' : 'Log in'}</button>
			</form>
		</main>
	);
}

// ---- own profile ----

// Partial update of /users/me: only changed fields are sent. A new password logs the user out everywhere
// (the backend revokes all their tokens), so the app goes back to the login page.
export function ProfilePage({ me, usernameLocked = false, showId = true, onSaved }) {
	const initial = { name: me.name, surname: me.surname, username: me.username, password: '', confirm: '' };
	const [values, field, setValues] = useFields(initial);
	const { error, busy, run, setError } = useSubmit();
	const [saved, setSaved] = useState(false);

	const submit = (e) => {
		e.preventDefault();
		setSaved(false);
		const changes = {};
		for (const key of ['name', 'surname', 'username']) {
			if (values[key] !== me[key]) changes[key] = values[key];
		}
		if (values.password || values.confirm) {
			if (values.password !== values.confirm) {
				setError(new ApiError(400, { detail: 'Validation failed', errors: { confirm: 'the passwords do not match' } }));
				return;
			}
			changes.password = values.password;
		}
		if (Object.keys(changes).length === 0) {
			setError(new ApiError(400, { detail: 'Nothing to save: no field was changed.' }));
			return;
		}
		run(async () => {
			const updated = await api('/users/me', { method: 'PATCH', body: changes });
			if (changes.password) {
				logout('Password changed: all your sessions were closed. Log in with the new password.');
				return;
			}
			setValues({ ...initial, name: updated.name, surname: updated.surname, username: updated.username });
			setSaved(true);
			onSaved(updated);
		});
	};

	const err = (name) => error?.fieldErrors[name];
	return (
		<Page title="My profile">
			<UserDetails user={me} showId={showId} />
			<form class="card" onSubmit={submit}>
				<h2>Edit profile</h2>
				<Banner kind="success">{saved && 'Profile saved.'}</Banner>
				<ErrorBanner error={error} />
				<div class="grid">
					<Field label="Name" {...field('name')} error={err('name')} />
					<Field label="Surname" {...field('surname')} error={err('surname')} />
					<Field label="Username" {...field('username')} error={err('username')} disabled={usernameLocked}
						hint={usernameLocked ? 'The SUPER_ADMIN username cannot be changed.' : 'Case-insensitive, stored in lower case.'} />
				</div>
				<div class="grid">
					<PasswordField label="New password" autoComplete="new-password" {...field('password')}
						error={err('password')} hint="Leave empty to keep it. At least 8 characters. Changing it logs you out." />
					<PasswordField label="Repeat new password" autoComplete="new-password" {...field('confirm')}
						error={err('confirm')} />
				</div>
				<button disabled={busy}>Save changes</button>
			</form>
		</Page>
	);
}

// ---- users ----

// showId: the technical id is only useful in the master console; the apps use it either way (URLs, requests).
export function UserDetails({ user, showId = true }) {
	return (
		<dl class="card details">
			<dt>Username</dt><dd>{user.username}</dd>
			<dt>Name</dt><dd>{user.name} {user.surname}</dd>
			<dt>Role</dt><dd><RoleBadge role={user.role} /></dd>
			<dt>Organization</dt><dd>{user.organization?.name ?? '— (above all organizations)'}</dd>
			{showId && <><dt>Id</dt><dd><code>{user.id}</code></dd></>}
		</dl>
	);
}

// linkBase: where a user's row links to (#/users/<id> by default), so the user page can lead back to the list.
export function UserTable({ users, showOrganization = false, empty = 'No users.', linkBase = '#/users' }) {
	if (users.length === 0) return <p class="muted">{empty}</p>;
	return (
		<table>
			<thead>
				<tr><th>Username</th><th>Name</th><th>Role</th>{showOrganization && <th>Organization</th>}</tr>
			</thead>
			<tbody>
				{users.map((user) => (
					<tr key={user.id}>
						<td><a href={`${linkBase}/${user.id}`}>{user.username}</a></td>
						<td>{user.name} {user.surname}</td>
						<td><RoleBadge role={user.role} /></td>
						{showOrganization && <td>{user.organization?.name ?? '—'}</td>}
					</tr>
				))}
			</tbody>
		</table>
	);
}

// One user, with a delete button when canDelete(user). After a delete it goes back to `back`.
// resetLinkBase: the store client's address. Whoever may delete a user may also create their password reset
// link (the backend applies the same rule), which points there.
export function UserPage({ id, back, canDelete, showId = true, resetLinkBase }) {
	const result = useLoad(() => api(`/users/${id}`), [id]);
	const { error, busy, run } = useSubmit();
	const remove = (user) => {
		if (!confirm(`Delete ${user.username}? They are logged out immediately. This cannot be undone.`)) return;
		run(async () => {
			await api(`/users/${user.id}`, { method: 'DELETE' });
			navigate(back.href.slice(1));
		});
	};
	return (
		<Page title="User" back={back}>
			<Loaded result={result}>
				{(user) => (
					<>
						<UserDetails user={user} showId={showId} />
						{error?.status === 409 && user.role === 'ADMIN'
							? <LastAdminBanner user={user} />
							: <ErrorBanner error={error} />}
						{canDelete(user) && <button class="danger" disabled={busy} onClick={() => remove(user)}>Delete user</button>}
						{canDelete(user) && resetLinkBase && <PasswordResetLinkCard user={user} base={resetLinkBase} />}
					</>
				)}
			</Loaded>
		</Page>
	);
}

// The backend refuses (409) to delete an organization's last ADMIN: explain what to do instead.
function LastAdminBanner({ user }) {
	return (
		<div class="banner error" role="alert">
			<strong>{user.username}</strong> is the last ADMIN of {user.organization.name}, and an organization always
			keeps at least one. To delete this user, first add another ADMIN on{' '}
			<a href={`#/organizations/${user.organization.id}`}>the organization page</a>.
		</div>
	);
}

// For a user who forgot their password: creates a one-time link (valid 3 hours) to hand over privately. The
// secret is shown only now; a new link replaces the previous one.
function PasswordResetLinkCard({ user, base }) {
	const [link, setLink] = useState(null);
	const { error, busy, run } = useSubmit();
	const create = () => run(async () => {
		const { token, expiresAt } = await api(`/users/${user.id}/password-reset`, { method: 'POST' });
		setLink({ url: `${base.replace(/\/+$/, '')}/#/reset-password/${token}`, expiresAt: new Date(expiresAt) });
	});
	return (
		<div class="card">
			<h2>Forgotten password</h2>
			<p class="muted">
				Create a one-time link for {user.username} to set a new password. You never see their password.
			</p>
			<ErrorBanner error={error} />
			{link && (
				<>
					<Field label="Reset link" readOnly value={link.url} onFocus={(e) => e.currentTarget.select()}
						hint={`Valid until ${link.expiresAt.toLocaleString()}, for one use. Anyone with this link can set the `
							+ 'password: hand it over privately.'} />
					<button type="button" onClick={() => navigator.clipboard?.writeText(link.url)}>Copy link</button>{' '}
				</>
			)}
			<button type="button" class={link ? 'secondary' : ''} disabled={busy} onClick={create}>
				{link ? 'Create a new link (cancels this one)' : 'Create password reset link'}
			</button>
		</div>
	);
}

// Opened from a reset link (#/reset-password/<token>), logged in or not: sets a new password. Afterwards every
// session of that user is closed and the link is used up.
export function ResetPasswordPage({ appName, token }) {
	const [values, field] = useFields({ password: '', confirm: '' });
	const { error, busy, run, setError } = useSubmit();
	const [done, setDone] = useState(false);
	const submit = (e) => {
		e.preventDefault();
		if (values.password !== values.confirm) {
			setError(new ApiError(400, { detail: 'Validation failed', errors: { confirm: 'the passwords do not match' } }));
			return;
		}
		run(async () => {
			await api('/auth/password-reset', { method: 'POST', body: { token, password: values.password } });
			setDone(true);
		});
	};
	const linkProblem = error?.fieldErrors.token;
	return (
		<main class="login">
			<form class="card" onSubmit={submit}>
				<h1>{appName}</h1>
				{done
					? (
						<>
							<Banner kind="success">Password changed. Your previous sessions were closed.</Banner>
							<p><a href="#/">Go to the login page</a></p>
						</>
					)
					: (
						<>
							<p class="muted">Choose a new password.</p>
							{linkProblem
								? <div class="banner error" role="alert">{linkProblem[0].toUpperCase() + linkProblem.slice(1)}.</div>
								: <ErrorBanner error={error} />}
							<PasswordField label="New password" autoComplete="new-password" autoFocus {...field('password')}
								error={error?.fieldErrors.password} hint="At least 8 characters." />
							<PasswordField label="Repeat new password" autoComplete="new-password" {...field('confirm')}
								error={error?.fieldErrors.confirm} />
							<button disabled={busy}>Set password</button>
						</>
					)}
			</form>
		</main>
	);
}

// Creates a user; the backend decides the role (SUPER_ADMIN -> ADMIN, ADMIN -> REGULAR in their organization).
export function CreateUserForm({ title, organizationId, onCreated }) {
	const empty = { name: '', surname: '', username: '', password: '' };
	const [values, field, setValues] = useFields(empty);
	const { error, busy, run } = useSubmit();
	const submit = (e) => {
		e.preventDefault();
		run(async () => {
			const created = await api('/users', {
				method: 'POST',
				body: organizationId ? { ...values, organizationId } : values,
			});
			setValues(empty);
			onCreated(created);
		});
	};
	const err = (name) => error?.fieldErrors[name];
	return (
		<form class="card" onSubmit={submit}>
			<h2>{title}</h2>
			<ErrorBanner error={error} />
			<div class="grid">
				<Field label="Name" {...field('name')} error={err('name')} />
				<Field label="Surname" {...field('surname')} error={err('surname')} />
				<Field label="Username" autoComplete="off" {...field('username')} error={err('username')} />
				<PasswordField label="Password" autoComplete="new-password" {...field('password')}
					error={err('password')} hint="At least 8 characters." />
			</div>
			<button disabled={busy}>Create</button>
		</form>
	);
}
