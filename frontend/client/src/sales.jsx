import { useState } from 'preact/hooks';

import { api } from '../../shared/api.js';
import { useLoad, useSubmit } from '../../shared/hooks.js';
import { Banner, ErrorBanner, Field, Loaded, Loading, Modal, Page } from '../../shared/ui.jsx';
import { DATE_TIME, EUROS, articlesPath, stockText, useChunks, useSearchTerm } from './lists.js';

// ---- new sale ----

// Most pieces of one article a line may hold (the backend refuses more): bigger quantities are split.
export const MAX_LINE_QUANTITY = 20;

// Money is added up in cents, so 0.1 + 0.2 doesn't show as 0.30000000000000004.
const cents = (price) => Math.round(Number(price) * 100);
const euros = (amountInCents) => EUROS.format(amountInCents / 100);
const lineCents = (line) => cents(line.article.price) * line.quantity;

let lineKeys = 0;
const newLine = (article, quantity) => ({ key: `${Date.now()}-${++lineKeys}`, article, quantity });

// Adds `quantity` pieces of the article: first to a line of the same article that holds less than 20, then to
// new lines of at most 20 each, at the end.
export function addToLines(lines, article, quantity) {
	const result = lines.map((line) => ({ ...line }));
	let left = quantity;
	const open = result.find((line) => line.article.id === article.id && line.quantity < MAX_LINE_QUANTITY);
	if (open) {
		const added = Math.min(left, MAX_LINE_QUANTITY - open.quantity);
		open.quantity += added;
		left -= added;
	}
	while (left > 0) {
		const quantityOfLine = Math.min(left, MAX_LINE_QUANTITY);
		result.push(newLine(article, quantityOfLine));
		left -= quantityOfLine;
	}
	return result;
}

// Sets the line's quantity: up to 20 stay on it, the rest is added as addToLines does.
export function setLineQuantity(lines, index, quantity) {
	const kept = Math.min(quantity, MAX_LINE_QUANTITY);
	const result = lines.map((line, i) => (i === index ? { ...line, quantity: kept } : line));
	return addToLines(result, lines[index].article, quantity - kept);
}

// The sale being put together, kept in sessionStorage (per user) so it survives a reload. null = none started.
function useDraft(me) {
	const key = `store.saleDraft.${me.id}`;
	const [draft, setDraftState] = useState(() => {
		try {
			return JSON.parse(sessionStorage.getItem(key));
		}
		catch {
			return null;
		}
	});
	const setDraft = (value) => {
		setDraftState(value);
		if (value === null) sessionStorage.removeItem(key);
		else sessionStorage.setItem(key, JSON.stringify(value));
	};
	return [draft, setDraft];
}

// Start a sale, add articles found by name or code (each opens the line modal to choose the quantity), edit or
// remove lines, then close it: POST /sales sends articles and quantities only, the backend prices the sale.
export function NewSalePage({ me }) {
	const [draft, setDraft] = useDraft(me);
	// The line modal: { article, quantity, index } (index of the edited line, undefined when adding).
	const [editing, setEditing] = useState(null);
	const [confirming, setConfirming] = useState(null); // 'close' | 'discard'
	const [closed, setClosed] = useState(null); // the last sale closed here, as answered by the backend
	const { error, busy, run, setError } = useSubmit();

	const closedBanner = closed && (
		<Banner kind="success">
			Sale closed: {closed.lineCount} {closed.lineCount === 1 ? 'line' : 'lines'}, total {EUROS.format(closed.total)}.
		</Banner>
	);

	if (!draft) {
		return (
			<Page title="New sale">
				{closedBanner}
				<p class="muted">No sale in progress.</p>
				<button onClick={() => setDraft({ lines: [] })}>Start new sale</button>
			</Page>
		);
	}

	const { lines } = draft;
	const totalCents = lines.reduce((sum, line) => sum + lineCents(line), 0);
	const setLines = (next) => {
		setError(null);
		setDraft({ ...draft, lines: next });
	};
	const saveLine = (quantity) => {
		const { article, index } = editing;
		setLines(index === undefined ? addToLines(lines, article, quantity) : setLineQuantity(lines, index, quantity));
		setEditing(null);
	};
	const closeSale = () => {
		setConfirming(null);
		setClosed(null);
		run(async () => {
			const sale = await api('/sales', {
				method: 'POST',
				body: { lines: lines.map((line) => ({ articleId: line.article.id, quantity: line.quantity })) },
			});
			setDraft({ lines: [] }); // ready for the next sale
			setClosed(sale);
		});
	};
	const lineError = (i) => error?.fieldErrors[`lines[${i}].articleId`] ?? error?.fieldErrors[`lines[${i}].quantity`];

	return (
		<Page title="New sale">
			{closedBanner}
			<ErrorBanner error={error} />
			<ArticlePicker onPick={(article) => setEditing({ article, quantity: 1 })} />
			{lines.length === 0
				? <p class="muted">No articles yet: search one above to add it.</p>
				: (
					<table class="draft">
						<thead>
							<tr>
								<th>Code</th><th>Description</th><th class="num">Price</th><th class="num">Quantity</th>
								<th class="num">Line total</th><th />
							</tr>
						</thead>
						<tbody>
							{lines.map((line, i) => (
								<tr key={line.key}>
									<td>{line.article.code}</td>
									<td>
										{line.article.description}
										{lineError(i) && <small class="field-error"> — {lineError(i)}</small>}
									</td>
									<td class="num">{EUROS.format(line.article.price)}</td>
									<td class="num">{line.quantity}</td>
									<td class="num">{euros(lineCents(line))}</td>
									<td class="actions">
										<button type="button" class="link"
											onClick={() => setEditing({ article: line.article, quantity: line.quantity, index: i })}>
											Edit
										</button>
										<button type="button" class="link danger"
											onClick={() => setLines(lines.filter((_, j) => j !== i))}>
											Remove
										</button>
									</td>
								</tr>
							))}
						</tbody>
						<tfoot>
							<tr><th colSpan={4}>Total</th><th class="num sale-total">{euros(totalCents)}</th><th /></tr>
						</tfoot>
					</table>
				)}
			<div class="buttons">
				<button disabled={busy || lines.length === 0} onClick={() => setConfirming('close')}>
					{busy ? 'Closing…' : 'Close sale'}
				</button>
				<button class="secondary" disabled={busy} onClick={() => setConfirming('discard')}>Discard sale</button>
			</div>

			{editing && (
				<LineModal article={editing.article} initialQuantity={editing.quantity}
					available={availableForLine(lines, editing.article, editing.index)}
					isNew={editing.index === undefined} onSave={saveLine} onClose={() => setEditing(null)} />
			)}
			{confirming === 'close' && (
				<Modal title="Confirm closing sale?" onClose={() => setConfirming(null)}>
					<p>{lines.length} {lines.length === 1 ? 'line' : 'lines'}, total {euros(totalCents)}.</p>
					<p class="muted small">Prices are taken from the catalog when the sale is closed.</p>
					<div class="buttons">
						<button onClick={closeSale}>Confirm</button>
						<button class="secondary" onClick={() => setConfirming(null)}>Back</button>
					</div>
				</Modal>
			)}
			{confirming === 'discard' && (
				<Modal title="Discard this sale?" onClose={() => setConfirming(null)}>
					<p>Its lines are thrown away; nothing is saved.</p>
					<div class="buttons">
						<button class="danger" onClick={() => {
							setConfirming(null);
							setError(null);
							setDraft(null);
						}}>Discard</button>
						<button class="secondary" onClick={() => setConfirming(null)}>Back</button>
					</div>
				</Modal>
			)}
		</Page>
	);
}

// Search box with a dropdown of matching articles (name or code) that can be sold (no sold-out ones), scrolled
// in chunks inside the dropdown.
function ArticlePicker({ onPick }) {
	const [text, setText] = useState('');
	const term = useSearchTerm(text);
	const open = text.trim() !== '' && term !== '';
	// Closed: nothing to load. Reopened: a fresh list (its marker is a new element).
	const list = useChunks(open ? term : '',
		(key, cursor) => (key ? articlesPath(key, cursor, { inStock: true }) : null));
	const pick = (article) => {
		setText('');
		onPick(article);
	};
	return (
		<div class="picker">
			<Field label="Add article" type="search" name="article" placeholder="Name or code" autocomplete="off"
				value={text} onInput={(e) => setText(e.currentTarget.value)} />
			{open && (
				<div class="dropdown" role="listbox" aria-label="Matching articles">
					{list.total !== null && <p class="muted small">{list.total} found for "{term}"</p>}
					{list.items.map((article) => (
						<button type="button" role="option" class="option" key={article.id} onClick={() => pick(article)}>
							<span class="code">{article.code}</span>
							<span>{article.description}</span>
							<span class="num">{EUROS.format(article.price)}</span>
							<span class="num stock">{article.stock == null ? '' : `${article.stock} in stock`}</span>
						</button>
					))}
					{list.error && <ErrorBanner error={list.error} />}
					{list.loading && <Loading />}
					<div ref={list.marker} />
				</div>
			)}
		</div>
	);
}

// Pieces of the article this line may still hold: its stock (as it was when picked) minus what the other lines of
// the draft already take. null = unlimited. The backend checks again against the current stock when closing.
export function availableForLine(lines, article, index) {
	if (article.stock == null) return null; // also undefined: a draft saved before articles had a stock
	const taken = lines
		.filter((line, i) => i !== index && line.article.id === article.id)
		.reduce((sum, line) => sum + line.quantity, 0);
	return Math.max(article.stock - taken, 0);
}

// Chooses the quantity of an article; the line total follows as you type. Quantities above 20 are split; more than
// `available` (null = unlimited) can't be chosen.
function LineModal({ article, initialQuantity, available, isNew, onSave, onClose }) {
	const [text, setText] = useState(String(initialQuantity));
	const typed = /^\d+$/.test(text.trim()) && Number(text) >= 1 ? Number(text) : null;
	const tooMany = typed !== null && available !== null && typed > available;
	const quantity = tooMany ? null : typed;
	const save = (e) => {
		e.preventDefault();
		if (quantity !== null) onSave(quantity);
	};
	const limits = `At most ${MAX_LINE_QUANTITY} per line: more are split over several lines.`;
	return (
		<Modal title={isNew ? 'Add line' : 'Edit line'} onClose={onClose}>
			<form onSubmit={save}>
				<dl class="details">
					<dt>Code</dt><dd>{article.code}</dd>
					<dt>Description</dt><dd>{article.description}</dd>
					<dt>Price</dt><dd>{EUROS.format(article.price)}</dd>
					<dt>Stock</dt><dd>{stockText(article.stock)}</dd>
				</dl>
				<Field label="Quantity" type="number" name="quantity" min="1" step="1" autoFocus value={text}
					onInput={(e) => setText(e.currentTarget.value)}
					error={tooMany ? `Only ${available} left in stock for this line` : null}
					hint={available === null ? limits : `${available} available for this line. ${limits}`} />
				<p>Line total: <strong class="line-total">{quantity === null ? '—' : euros(cents(article.price) * quantity)}</strong></p>
				<div class="buttons">
					<button disabled={quantity === null}>{isNew ? 'Add to sale' : 'Save line'}</button>
					<button type="button" class="secondary" onClick={onClose}>Cancel</button>
				</div>
			</form>
		</Modal>
	);
}

// ---- sale journal ----

// The organization's sales, newest first, scrolled in chunks of 20 (GET /sales has no total). A click opens one.
export function SaleJournalPage() {
	const list = useChunks('', (_, cursor) => (cursor ? `/sales?after=${encodeURIComponent(cursor)}` : '/sales'));
	const [openId, setOpenId] = useState(null);
	return (
		<Page title="Sale journal">
			{list.done && list.items.length === 0 && <p class="muted">No sales yet.</p>}
			{list.items.length > 0 && (
				<table class="journal">
					<thead>
						<tr><th>Date</th><th>Sold by</th><th class="num">Lines</th><th class="num">Total</th></tr>
					</thead>
					<tbody>
						{list.items.map((sale) => (
							<tr key={sale.id} class="clickable" onClick={() => setOpenId(sale.id)}>
								<td><button type="button" class="link">{DATE_TIME.format(new Date(sale.createdAt))}</button></td>
								<td>{sale.createdBy}</td>
								<td class="num">{sale.lineCount}</td>
								<td class="num">{EUROS.format(sale.total)}</td>
							</tr>
						))}
					</tbody>
				</table>
			)}
			{list.error && <ErrorBanner error={list.error} />}
			{list.loading && <Loading />}
			<div ref={list.marker} />
			{openId && <SaleModal id={openId} onClose={() => setOpenId(null)} />}
		</Page>
	);
}

// One sale with its lines (GET /sales/{id}). A click on a line shows its article as it is today: the line keeps
// the price at sale time, the article shows its current sale price.
function SaleModal({ id, onClose }) {
	const sale = useLoad(() => api(`/sales/${id}`), [id]);
	const [selected, setSelected] = useState(null);
	return (
		<Modal title="Sale" onClose={onClose} wide>
			<Loaded result={sale}>
				{(s) => {
					const line = s.lines.find((l) => l.id === selected);
					return (
						<>
							<dl class="details">
								<dt>Date</dt><dd>{DATE_TIME.format(new Date(s.createdAt))}</dd>
								<dt>Sold by</dt><dd>{s.createdBy}</dd>
								<dt>Lines</dt><dd>{s.lineCount}</dd>
								<dt>Total</dt><dd><strong>{EUROS.format(s.total)}</strong></dd>
							</dl>
							<table class="sale-lines">
								<thead>
									<tr>
										<th class="num">#</th><th>Code</th><th>Description</th><th class="num">Quantity</th>
										<th class="num">Price at sale time</th><th class="num">Line total</th>
									</tr>
								</thead>
								<tbody>
									{s.lines.map((l) => (
										<tr key={l.id} class={`clickable${l.id === selected ? ' selected' : ''}`}
											aria-selected={l.id === selected} onClick={() => setSelected(l.id)}>
											<td class="num">{l.position}</td>
											<td>{l.articleCode}</td>
											<td>{l.articleDescription}</td>
											<td class="num">{l.quantity}</td>
											<td class="num">{EUROS.format(l.priceAtSaleTime)}</td>
											<td class="num">{EUROS.format(l.total)}</td>
										</tr>
									))}
								</tbody>
							</table>
							{line
								? (
									<section class="card article-details">
										<h3>Article of line {line.position}</h3>
										<dl class="details">
											<dt>Code</dt><dd>{line.articleCode}</dd>
											<dt>Description</dt><dd>{line.articleDescription}</dd>
											<dt>Current sale price</dt><dd>{EUROS.format(line.articleCurrentPrice)}</dd>
										</dl>
									</section>
								)
								: <p class="muted small">Click a line to see its article and current sale price.</p>}
						</>
					);
				}}
			</Loaded>
		</Modal>
	);
}
