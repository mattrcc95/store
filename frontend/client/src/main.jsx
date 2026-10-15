import { render } from 'preact';

import '../../shared/style.css';
import { api } from '../../shared/api.js';
import { useLoad, useLoggedIn, useRoute } from '../../shared/hooks.js';
import {
	CreateUserForm, ErrorBanner, Loaded, Loading, LoginPage, NotFound, Page, ProfilePage, Shell, UserPage, UserTable,
} from '../../shared/ui.jsx';

// Store client: for ADMIN and REGULAR users. Everybody manages their own profile; an ADMIN also manages the
// REGULAR users of their organization (list, view, create, delete). The SUPER_ADMIN uses the master console.

function App() {
	return useLoggedIn()
		? <ClientApp />
		: <LoginPage appName="Store" subtitle="Log in to your organization's account."
			allowedRoles={['ADMIN', 'REGULAR']}
			wrongRoleMessage="The SUPER_ADMIN logs in to the master console, not here." />;
}

function ClientApp() {
	const route = useRoute();
	const me = useLoad(() => api('/users/me'), []);
	if (me.error) return <main class="content"><ErrorBanner error={me.error} /></main>;
	if (!me.data) return <main class="content"><Loading /></main>;

	const isAdmin = me.data.role === 'ADMIN';
	const nav = [
		...(isAdmin ? [{ href: '#/users', label: 'Users', active: route[0] === 'users' }] : []),
		{ href: '#/profile', label: 'My profile', active: route[0] === 'profile' },
	];
	return (
		<Shell appName="Store" nav={nav} me={me.data}>
			<ClientPage route={route} me={me.data} isAdmin={isAdmin} onProfileSaved={me.reload} />
		</Shell>
	);
}

function ClientPage({ route, me, isAdmin, onProfileSaved }) {
	const [section, id] = route;
	if (!section) return isAdmin ? <UsersPage me={me} /> : <ProfilePage me={me} onSaved={onProfileSaved} />;
	if (section === 'profile' && !id) return <ProfilePage me={me} onSaved={onProfileSaved} />;
	if (isAdmin && section === 'users' && !id) return <UsersPage me={me} />;
	// Whoever an ADMIN can open, they can delete (only REGULARs of their own organization are visible).
	if (isAdmin && section === 'users') return <UserPage id={id} back={{ href: '#/users', label: 'Users' }} canDelete={() => true} />;
	return <NotFound />;
}

function UsersPage({ me }) {
	const users = useLoad(() => api('/users'), []);
	return (
		<Page title={`Users of ${me.organization.name}`}>
			<p class="muted">The REGULAR users of your organization. You can add and delete them, not modify them.</p>
			<Loaded result={users}>
				{(list) => <UserTable users={list} empty="No REGULAR users yet." />}
			</Loaded>
			<CreateUserForm title="Add a REGULAR user" onCreated={users.reload} />
		</Page>
	);
}

render(<App />, document.getElementById('app'));
