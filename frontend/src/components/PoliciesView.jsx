import React, { useMemo, useState } from 'react';
import { policiesApi } from '../api/client';
import { EditIcon, PlusIcon, SearchIcon, ShieldIcon, TrashIcon } from './Icons';
import { EmptyState, formatMoney, Modal, StatusBadge } from './Shared';

const STATUS_FILTERS = ['ALL', 'ACTIVE', 'EXPIRED', 'CANCELLED'];

export default function PoliciesView({
  policies,
  claims,
  canManage,
  canDeletePolicy,
  token,
  onRefresh,
  onNotify,
  externalModalOpen,
  onCloseExternalModal,
}) {
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [modalMode, setModalMode] = useState(null); // 'create' | 'edit' | null
  const [editingPolicy, setEditingPolicy] = useState(null);
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [form, setForm] = useState({ userId: '1', coverageAmount: '25000', policyStatus: 'ACTIVE' });
  const [busy, setBusy] = useState(false);

  const isCreateOpen = canManage && (modalMode === 'create' || externalModalOpen);

  const policyClaimStats = useMemo(() => {
    const map = {};
    for (const c of claims) {
      if (!map[c.policyId]) {
        map[c.policyId] = { count: 0, used: 0 };
      }
      map[c.policyId].count += 1;
      if (c.status === 'VALIDATED' || c.status === 'APPROVED') {
        map[c.policyId].used += Number(c.claimAmount || 0);
      }
    }
    return map;
  }, [claims]);

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase();
    return policies
      .filter((p) => (statusFilter === 'ALL' ? true : p.policyStatus === statusFilter))
      .filter((p) => {
        if (!q) return true;
        const code = `pol-${String(p.policyId).padStart(4, '0')}`;
        return (
          code.includes(q) ||
          String(p.policyId).includes(q) ||
          String(p.userId).includes(q) ||
          String(p.policyStatus).toLowerCase().includes(q)
        );
      })
      .sort((a, b) => (b.policyId || 0) - (a.policyId || 0));
  }, [policies, search, statusFilter]);

  function openCreate() {
    if (!canManage) return;
    setForm({ userId: '1', coverageAmount: '25000', policyStatus: 'ACTIVE' });
    setEditingPolicy(null);
    setModalMode('create');
  }

  function openEdit(policy) {
    if (!canManage) return;
    setEditingPolicy(policy);
    setForm({
      userId: String(policy.userId ?? ''),
      coverageAmount: String(policy.coverageAmount ?? ''),
      policyStatus: policy.policyStatus || 'ACTIVE',
    });
    setModalMode('edit');
  }

  function closeModal() {
    setModalMode(null);
    setEditingPolicy(null);
    if (externalModalOpen && onCloseExternalModal) {
      onCloseExternalModal();
    }
  }

  async function handleSave(event) {
    event.preventDefault();
    setBusy(true);
    try {
      const payload = {
        userId: Number(form.userId),
        coverageAmount: Number(form.coverageAmount),
        policyStatus: form.policyStatus,
      };
      if (editingPolicy) {
        await policiesApi.update(editingPolicy.policyId, payload, token);
        onNotify(`Policy POL-${String(editingPolicy.policyId).padStart(4, '0')} updated`, 'success');
      } else {
        const created = await policiesApi.create(payload, token);
        onNotify(`Policy POL-${String(created.policyId).padStart(4, '0')} created`, 'success');
      }
      closeModal();
      await onRefresh();
    } catch (err) {
      onNotify(err.message, 'error');
    } finally {
      setBusy(false);
    }
  }

  async function handleDelete() {
    if (!deleteTarget || !canDeletePolicy) return;
    setBusy(true);
    try {
      await policiesApi.remove(deleteTarget.policyId, token);
      onNotify(`Policy POL-${String(deleteTarget.policyId).padStart(4, '0')} deleted`, 'success');
      setDeleteTarget(null);
      await onRefresh();
    } catch (err) {
      onNotify(err.message, 'error');
    } finally {
      setBusy(false);
    }
  }

  const tableClass = canManage ? 'table-5' : 'table-4';

  return (
    <div className="content">
      <div className="section-toolbar">
        <div>
          <p className="eyebrow">POLICY PORTFOLIO</p>
          <h2>Coverage at a glance</h2>
          <p>
            {canManage
              ? 'Issue, update, and monitor policy coverage limits across customers.'
              : 'Review your active protection, coverage limits, and remaining balances.'}
          </p>
        </div>
        {canManage && (
          <button type="button" className="button button-primary" onClick={openCreate}>
            <PlusIcon />
            <span>New policy</span>
          </button>
        )}
      </div>

      <div className="controls-bar">
        <div className="search-box">
          <SearchIcon />
          <input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search by policy ID or customer ID…"
          />
        </div>
        <div className="pill-tabs">
          {STATUS_FILTERS.map((status) => (
            <button
              type="button"
              key={status}
              className={statusFilter === status ? 'pill-tab active' : 'pill-tab'}
              onClick={() => setStatusFilter(status)}
            >
              {status}
            </button>
          ))}
        </div>
      </div>

      <section className="panel table-panel">
        <div className={`table-header ${tableClass}`}>
          <span>Policy</span>
          <span>Customer</span>
          <span>Coverage / Remaining</span>
          <span>Status</span>
          {canManage && <span className="align-right">Actions</span>}
        </div>

        {filtered.length > 0 ? (
          filtered.map((policy) => {
            const stat = policyClaimStats[policy.policyId] || { count: 0, used: 0 };
            const remaining = Math.max(0, Number(policy.coverageAmount || 0) - stat.used);
            return (
              <div className={`table-row ${tableClass}`} key={policy.policyId}>
                <div>
                  <strong className="id-cell">POL-{String(policy.policyId).padStart(4, '0')}</strong>
                  <small className="sub-meta">{stat.count} linked claims</small>
                </div>
                <span>Customer #{policy.userId}</span>
                <div>
                  <b>{formatMoney(policy.coverageAmount)}</b>
                  <small className="sub-meta">{formatMoney(remaining)} remaining</small>
                </div>
                <StatusBadge value={policy.policyStatus} />
                {canManage && (
                  <div className="row-actions">
                    <button
                      type="button"
                      className="small-button"
                      onClick={() => openEdit(policy)}
                      title="Edit policy"
                    >
                      <EditIcon />
                      <span>Edit</span>
                    </button>
                    {canDeletePolicy && (
                      <button
                        type="button"
                        className="small-button reject"
                        onClick={() => setDeleteTarget(policy)}
                        title="Delete policy (Admin only)"
                      >
                        <TrashIcon />
                      </button>
                    )}
                  </div>
                )}
              </div>
            );
          })
        ) : (
          <EmptyState
            icon={<ShieldIcon />}
            title={policies.length ? 'No matching policies' : 'No policies found'}
            text={
              policies.length
                ? 'Try clearing your search or status filter.'
                : canManage
                  ? 'Issue a new policy to start underwriting coverage.'
                  : 'Policies assigned to your User ID will appear here.'
            }
            action={
              !policies.length &&
              canManage && (
                <button type="button" className="button button-primary" onClick={openCreate}>
                  Create first policy
                </button>
              )
            }
          />
        )}
      </section>

      <Modal
        open={isCreateOpen || (canManage && modalMode === 'edit')}
        onClose={closeModal}
        title={editingPolicy ? `Edit POL-${String(editingPolicy.policyId).padStart(4, '0')}` : 'Issue new policy'}
        subtitle="Changes sync directly with Policy Service."
      >
        <form id="policy-form" onSubmit={handleSave} className="stack-form">
          <label className="field">
            <span>Customer / User ID</span>
            <input
              required
              type="number"
              min="1"
              value={form.userId}
              onChange={(e) => setForm({ ...form, userId: e.target.value })}
              placeholder="e.g. 2"
            />
          </label>
          <label className="field">
            <span>Coverage Amount (USD)</span>
            <input
              required
              type="number"
              min="1"
              step="0.01"
              value={form.coverageAmount}
              onChange={(e) => setForm({ ...form, coverageAmount: e.target.value })}
              placeholder="e.g. 25000"
            />
          </label>
          <label className="field">
            <span>Policy Status</span>
            <select
              value={form.policyStatus}
              onChange={(e) => setForm({ ...form, policyStatus: e.target.value })}
            >
              <option value="ACTIVE">ACTIVE</option>
              <option value="EXPIRED">EXPIRED</option>
              <option value="CANCELLED">CANCELLED</option>
            </select>
          </label>
          <div className="modal-actions">
            <button type="button" className="button button-secondary" onClick={closeModal}>
              Cancel
            </button>
            <button type="submit" className="button button-primary" disabled={busy}>
              {busy ? 'Saving…' : editingPolicy ? 'Save changes' : 'Create policy'}
            </button>
          </div>
        </form>
      </Modal>

      <Modal
        open={Boolean(deleteTarget) && canDeletePolicy}
        onClose={() => setDeleteTarget(null)}
        title="Delete policy"
        subtitle={
          deleteTarget
            ? `Are you sure you want to delete POL-${String(deleteTarget.policyId).padStart(4, '0')}?`
            : ''
        }
      >
        <p className="confirm-copy">
          This removes the policy record from Policy Service. Existing claims referencing this policy
          ID will remain in Claim Service.
        </p>
        <div className="modal-actions">
          <button type="button" className="button button-secondary" onClick={() => setDeleteTarget(null)}>
            Cancel
          </button>
          <button type="button" className="button button-danger" disabled={busy} onClick={handleDelete}>
            {busy ? 'Deleting…' : 'Delete policy'}
          </button>
        </div>
      </Modal>
    </div>
  );
}
