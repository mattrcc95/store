import { render } from 'preact';
import { useState } from 'preact/hooks';

import '../../shared/style.css';
import { api } from '../../shared/api.js';
import { navigate, useLoad, useLoggedIn, useRoute, useSubmit } from '../../shared/hooks.js';
import {
	CreateUserForm, ErrorBanner, Field, Loaded, Loading, LoginPage, NotFound, Page, ProfilePage, Shell, UserPage,
	UserTable, useFields,
} from '../../shared/ui.jsx';

// Master console: for the SUPER_ADMIN only. Manages organizations (create, rename, delete with all their
// users) and sees/deletes every user; creates the ADMINs of each organization. Modifies nobody but himself.

function App() {
	return useLoggedIn()
		? <ConsoleApp />
		: <LoginPage appName="Master console" subtitle="Store administration, SUPER_ADMIN only."
			allowedRoles={['SUPER_ADMIN']}
			wrongRoleMessage="Only the SUPER_ADMIN can use the master console. ADMIN and REGULAR users log in to the Store client." />;
}

function ConsoleApp() {
	const route = useRoute();
	const me = useLoad(() => api('/users/me'), []);
	if (me.error) return <main class="content"><ErrorBanner error={me.error} /></main>;
	if (!me.data) return <main class="content"><Loading /></main>;

	const nav = [
		{ href: '#/organizations', label: 'Organizations', active: !route[0] || route[0] === 'organizations' },
		{ href: '#/users', label: 'All users', active: route[0] === 'users' },
		{ href: '#/profile', label: 'My profile', active: route[0] === 'profile' },
	];
	return (
		<Shell appName="Master console" nav={nav} me={me.data}>
			<ConsolePage route={route} me={me.data} onProfileSaved={me.reload} />
		</Shell>
	);
}

function ConsolePage({ route, me, onProfileSaved }) {
	const [section, id, sub, subId] = route;
	const notMe = (user) => user.id !== me.id;
	if (!section || (section === 'organizations' && !id)) return <OrganizationsPage />;
	if (section === 'organizations' && !sub) return <OrganizationPage id={id} />;
	// A user opened from an organization's page: back (and after a delete) to that organization.
	if (section === 'organizations' && sub === 'users' && subId) {
		return <UserPage id={subId} back={{ href: `#/organizations/${id}`, label: 'Organization' }} canDelete={notMe} />;
	}
	if (section === 'users' && !id) return <AllUsersPage />;
	if (section === 'users') {
		return <UserPage id={id} back={{ href: '#/users', label: 'All users' }} canDelete={notMe} />;
	}
	if (section === 'profile' && !id) return <ProfilePage me={me} usernameLocked onSaved={onProfileSaved} />;
	return <NotFound />;
}

// ---- organizations ----

// Organizations with their number of ADMINs and REGULARs (counted from the full user list).
function OrganizationsPage() {
	const data = useLoad(async () => {
		const [organizations, users] = await Promise.all([api('/organizations'), api('/users')]);
		const count = (organizationId, role) =>
			users.filter((user) => user.organization?.id === organizationId && user.role === role).length;
		return organizations.map((organization) => ({
			...organization,
			admins: count(organization.id, 'ADMIN'),
			regulars: count(organization.id, 'REGULAR'),
		}));
	}, []);
	return (
		<Page title="Organizations">
			<Loaded result={data}>
				{(organizations) => organizations.length === 0
					? <p class="muted">No organizations yet.</p>
					: (
						<table>
							<thead><tr><th>Name</th><th>ADMINs</th><th>REGULARs</th></tr></thead>
							<tbody>
								{organizations.map((organization) => (
									<tr key={organization.id}>
										<td><a href={`#/organizations/${organization.id}`}>{organization.name}</a></td>
										<td>{organization.admins}</td>
										<td>{organization.regulars}</td>
									</tr>
								))}
							</tbody>
						</table>
					)}
			</Loaded>
			<NameForm title="New organization" button="Create"
				save={(name) => api('/organizations', { method: 'POST', body: { name } })}
				onSaved={(created) => navigate(`/organizations/${created.id}`)} />
		</Page>
	);
}

function OrganizationPage({ id }) {
	const data = useLoad(async () => {
		const [organization, users] = await Promise.all([
			api(`/organizations/${id}`),
			api(`/users?organizationId=${id}`),
		]);
		return { organization, users };
	}, [id]);
	return (
		<Loaded result={data}>
			{({ organization, users }) => (
				<Page title={organization.name} back={{ href: '#/organizations', label: 'Organizations' }}>
					{!users.some((user) => user.role === 'ADMIN') && (
						<div class="banner warning">This organization has no ADMIN yet: create one below.</div>
					)}
					<UserTable users={users} empty="No users yet." linkBase={`#/organizations/${organization.id}/users`} />
					<CreateUserForm title={`Add an ADMIN to ${organization.name}`} organizationId={organization.id}
						onCreated={data.reload} />
					<NameForm title="Rename" button="Rename" initial={organization.name}
						save={(name) => api(`/organizations/${id}`, { method: 'PATCH', body: { name } })}
						onSaved={data.reload} />
					<DeleteOrganization organization={organization} userCount={users.length} />
				</Page>
			)}
		</Loaded>
	);
}

// Create or rename: a single "name" field.
function NameForm({ title, button, initial = '', save, onSaved }) {
	const [values, field, setValues] = useFields({ name: initial });
	const { error, busy, run } = useSubmit();
	const submit = (e) => {
		e.preventDefault();
		run(async () => {
			const saved = await save(values.name);
			setValues({ name: initial ? saved.name : '' });
			onSaved(saved);
		});
	};
	return (
		<form class="card" onSubmit={submit}>
			<h2>{title}</h2>
			<ErrorBanner error={error} />
			<div class="row">
				<Field label="Name" {...field('name')} error={error?.fieldErrors.name} />
				<button disabled={busy}>{button}</button>
			</div>
		</form>
	);
}

// Deleting an organization deletes all its users too: confirmed by typing its name.
function DeleteOrganization({ organization, userCount }) {
	const { error, busy, run } = useSubmit();
	const [typed, setTyped] = useState('');
	const remove = (e) => {
		e.preventDefault();
		run(async () => {
			await api(`/organizations/${organization.id}`, { method: 'DELETE' });
			navigate('/organizations');
		});
	};
	return (
		<form class="card" onSubmit={remove}>
			<h2>Delete organization</h2>
			<p>
				This permanently deletes <strong>{organization.name}</strong> and <strong>all its {userCount} user(s)</strong>,
				who are logged out immediately. Type the organization name to confirm.
			</p>
			<ErrorBanner error={error} />
			<div class="row">
				<Field label="Organization name" value={typed} onInput={(e) => setTyped(e.currentTarget.value)} />
				<button class="danger" disabled={busy || typed !== organization.name}>Delete organization</button>
			</div>
		</form>
	);
}

// ---- users ----

function AllUsersPage() {
	const [organizationId, setOrganizationId] = useState('');
	const organizations = useLoad(() => api('/organizations'), []);
	const users = useLoad(() => api(organizationId ? `/users?organizationId=${organizationId}` : '/users'), [organizationId]);
	return (
		<Page title="All users">
			<label class="field">
				<span>Organization</span>
				<select value={organizationId} onChange={(e) => setOrganizationId(e.currentTarget.value)}>
					<option value="">All organizations</option>
					{(organizations.data ?? []).map((organization) => (
						<option key={organization.id} value={organization.id}>{organization.name}</option>
					))}
				</select>
			</label>
			<Loaded result={users}>
				{(list) => <UserTable users={list} showOrganization />}
			</Loaded>
			<p class="muted">ADMINs are created from their organization's page.</p>
		</Page>
	);
}

render(<App />, document.getElementById('app'));
