import { useState } from 'preact/hooks';

import { api } from '../../shared/api.js';
import { useLoad, useSubmit } from '../../shared/hooks.js';
import { Banner, ErrorBanner, Field, Icon, Loaded, Loading, Modal, Page, useFields } from '../../shared/ui.jsx';
import { EUROS, articlesPath, stockText, useChunks, useSearchTerm } from './lists.js';

// The article catalog: the common articles (read-only) and the organization's own, which its ADMINs create, edit
// and delete. Everybody can open an article to see it.

// Infinite scroll over GET /articles (see useChunks): the whole catalog, or the matches of the search box once
// typing pauses. A click on a row opens the article.
export function ArticlesPage({ isAdmin }) {
	const [text, setText] = useState('');
	const catalog = useChunks(useSearchTerm(text), articlesPath);
	const { key: term, total } = catalog;
	const [creating, setCreating] = useState(false);
	const [openId, setOpenId] = useState(null);
	const [notice, setNotice] = useState(null); // what the last change did, e.g. "Article A-000003 created."
	const changed = (message) => {
		setNotice(message);
		catalog.reload();
	};
	return (
		<Page title="Articles">
			<Banner kind="success">{notice}</Banner>
			{isAdmin && (
				<div class="buttons page-actions">
					<button type="button" onClick={() => setCreating(true)}>Create article</button>
				</div>
			)}
			<Field label="Search" type="search" name="q" placeholder="Name or code" autocomplete="off" value={text}
				onInput={(e) => setText(e.currentTarget.value)} />
			{total !== null && (
				<p class="muted">{term ? `${total} found for "${term}".` : `${total} articles in the catalog.`}</p>
			)}
			{catalog.items.length > 0 && (
				<table class="articles">
					<thead>
						<tr><th>Code</th><th>Description</th><th class="num">Price</th><th class="num">Stock</th></tr>
					</thead>
					<tbody>
						{catalog.items.map((article) => (
							<tr key={article.id} class="clickable" onClick={() => setOpenId(article.id)}>
								<td><button type="button" class="link">{article.code}</button></td>
								<td>{article.description}</td>
								<td class="num">{EUROS.format(article.price)}</td>
								<td class="num">{stockText(article.stock)}</td>
							</tr>
						))}
					</tbody>
				</table>
			)}
			{catalog.error && <ErrorBanner error={catalog.error} />}
			{catalog.loading && <Loading />}
			<div ref={catalog.marker} />

			{creating && (
				<CreateArticleModal onClose={() => setCreating(false)} onCreated={(article) => {
					setCreating(false);
					changed(`Article ${article.code} created.`);
				}} />
			)}
			{openId && (
				<ArticleModal id={openId} isAdmin={isAdmin} onClose={() => setOpenId(null)}
					onSaved={(article) => changed(`Article ${article.code} saved.`)}
					onDeleted={(article) => {
						setOpenId(null);
						changed(`Article ${article.code} deleted.`);
					}} />
			)}
		</Page>
	);
}

// ---- create / edit ----

const MAX_STOCK = 2147483647;

// The client-side checks of the article form: a field left empty, or a value the backend would refuse anyway
// (its rules: price 0..9999999999.99 with 2 decimals at most, stock a whole number from 0). The backend still
// checks everything; its messages are shown on the same fields.
export function checkArticle(values) {
	const errors = {};
	const description = values.description.trim();
	const price = values.price.trim();
	const stock = values.stock.trim();
	if (!description) errors.description = 'Required';
	if (!price) errors.price = 'Required';
	else if (!/^\d{1,10}(\.\d{1,2})?$/.test(price)) errors.price = 'A price from 0, with at most 2 decimals (e.g. 4.90)';
	if (!stock) errors.stock = 'Required';
	else if (!/^\d+$/.test(stock) || Number(stock) > MAX_STOCK) errors.stock = 'A whole number from 0';
	return errors;
}

// Description, price and stock (the code and the organization are set by the backend). Nothing is sent while a
// check fails: the failing fields turn red when submitting, and a field's message goes away once it is edited.
function ArticleForm({ initial, submitLabel, busy, error, onSubmit, onCancel }) {
	const [values, field] = useFields(initial);
	const [invalid, setInvalid] = useState({});
	const submit = (e) => {
		e.preventDefault();
		const errors = checkArticle(values);
		setInvalid(errors);
		if (Object.keys(errors).length > 0) return;
		onSubmit({
			description: values.description.trim(),
			price: Number(values.price.trim()),
			stock: Number(values.stock.trim()),
		});
	};
	const input = (name) => {
		const props = field(name);
		return {
			...props,
			onInput: (e) => {
				setInvalid(({ [name]: _, ...others }) => others);
				props.onInput(e);
			},
			error: invalid[name] ?? error?.fieldErrors[name],
		};
	};
	return (
		<form onSubmit={submit}>
			<ErrorBanner error={error} />
			<Field label="Description" autocomplete="off" {...input('description')} />
			<div class="grid">
				<Field label="Price (€)" inputMode="decimal" autocomplete="off" {...input('price')} />
				<Field label="Stock" inputMode="numeric" autocomplete="off" {...input('stock')} />
			</div>
			<div class="buttons">
				<button disabled={busy}>{submitLabel}</button>
				<button type="button" class="secondary" onClick={onCancel}>Cancel</button>
			</div>
		</form>
	);
}

// POST /articles. Stock starts at 0.
function CreateArticleModal({ onClose, onCreated }) {
	const { error, busy, run } = useSubmit();
	const create = (body) => run(async () => onCreated(await api('/articles', { method: 'POST', body })));
	return (
		<Modal title="Create article" onClose={onClose}>
			<p class="muted small">The code is given by the system (A-000001, A-000002, …).</p>
			<ArticleForm initial={{ description: '', price: '', stock: '0' }} submitLabel="Create" busy={busy}
				error={error} onSubmit={create} onCancel={onClose} />
		</Modal>
	);
}

// ---- one article ----

const TrashIcon = () => (
	<Icon>
		<polyline points="3 6 5 6 21 6" />
		<path d="M19 6l-1 14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2L5 6" />
		<path d="M10 11v6" />
		<path d="M14 11v6" />
		<path d="M9 6V4a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2" />
	</Icon>
);

// GET /articles/{id}. ADMINs can edit (description, price, stock: PATCH) and delete (after confirming in a bar at
// the bottom) their organization's articles; common articles and REGULARs only see it.
function ArticleModal({ id, isAdmin, onClose, onSaved, onDeleted }) {
	const result = useLoad(() => api(`/articles/${id}`), [id]);
	const [editing, setEditing] = useState(false);
	const [confirmingDelete, setConfirmingDelete] = useState(false);
	const saving = useSubmit();
	const deleting = useSubmit();

	const save = (body) => saving.run(async () => {
		const updated = await api(`/articles/${id}`, { method: 'PATCH', body });
		setEditing(false);
		result.reload();
		onSaved(updated);
	});
	const remove = async (article) => {
		await deleting.run(async () => {
			await api(`/articles/${id}`, { method: 'DELETE' });
			onDeleted(article);
		});
		setConfirmingDelete(false);
	};

	return (
		<Modal title={editing ? 'Edit article' : 'Article'} onClose={onClose}>
			<Loaded result={result}>
				{(article) => {
					const editable = isAdmin && article.organizationId !== null;
					if (editing) {
						return (
							<>
								<dl class="details"><dt>Code</dt><dd>{article.code}</dd></dl>
								<ArticleForm submitLabel="Save" busy={saving.busy} error={saving.error} onSubmit={save}
									initial={{ description: article.description, price: String(article.price), stock: String(article.stock) }}
									onCancel={() => {
										saving.setError(null);
										setEditing(false);
									}} />
							</>
						);
					}
					return (
						<>
							<dl class="details">
								<dt>Code</dt><dd>{article.code}</dd>
								<dt>Description</dt><dd>{article.description}</dd>
								<dt>Price</dt><dd>{EUROS.format(article.price)}</dd>
								<dt>Stock</dt><dd>{stockText(article.stock)}</dd>
								<dt>Catalog</dt><dd>{article.organizationId === null ? 'Common (read-only)' : 'Your organization'}</dd>
							</dl>
							<ErrorBanner error={deleting.error} />
							{editable && (
								<div class="buttons">
									<button type="button" onClick={() => {
										deleting.setError(null);
										setEditing(true);
									}}>Edit</button>
									<button type="button" class="trash" aria-label="Delete article" title="Delete article"
										disabled={deleting.busy} onClick={() => setConfirmingDelete(true)}>
										<TrashIcon />
									</button>
								</div>
							)}
							{confirmingDelete && (
								<div class="snackbar" role="alertdialog" aria-label="Confirm deletion">
									<span>Are you sure you want to delete the article <strong>{article.description}</strong>?</span>
									<div class="buttons">
										<button type="button" class="danger" disabled={deleting.busy} onClick={() => remove(article)}>
											Yes
										</button>
										<button type="button" class="secondary" onClick={() => setConfirmingDelete(false)}>No</button>
									</div>
								</div>
							)}
						</>
					);
				}}
			</Loaded>
		</Modal>
	);
}
