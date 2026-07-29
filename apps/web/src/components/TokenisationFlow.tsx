import type { PolicyIntegrity } from '../api/types'
import { formatDateRange, formatDateTime } from '../content/format'

/**
 * Shows how a legal insurance document becomes governed digital state.
 *
 * Every value here is read from the live policy: the document digest is
 * recomputed from the stored bytes, and the ledger fields are the ones the
 * contract actually holds. Nothing is illustrative.
 */
export function TokenisationFlow({ integrity }: { integrity: PolicyIntegrity }) {
  const verified = integrity.documentDigestVerified
  const digest = integrity.documentCommitment.replace(/^sha256:/, '')
  const digestHead = digest.slice(0, 16)
  const digestTail = digest.slice(-16)

  return (
    <section className="tokenisation" aria-labelledby="tokenisation-heading">
      <div className="tokenisation__intro">
        <p className="section-eyebrow">Digitisation</p>
        <h2 id="tokenisation-heading">How this policy becomes a digital asset</h2>
        <p>
          The legal document never leaves our systems. What the ledger holds is a
          governed, non-transferable record bound to an immutable rule version, plus
          a cryptographic commitment to the document it represents.
        </p>
      </div>

      <ol className="tokenisation__flow">
        <li className="tokenisation__stage tokenisation__stage--document">
          <p className="tokenisation__stage-index">1</p>
          <h3>Legal policy document</h3>
          <p className="tokenisation__stage-body">
            Deterministically generated PDF, stored immutably off ledger. A database
            trigger rejects any update or delete.
          </p>
          <p className="tokenisation__tag tokenisation__tag--off">Never on ledger</p>
        </li>

        <li className="tokenisation__stage tokenisation__stage--digest">
          <p className="tokenisation__stage-index">2</p>
          <h3>SHA-256 commitment</h3>
          <code className="tokenisation__digest">
            <span>{digestHead}</span>
            <span className="tokenisation__digest-ellipsis">…</span>
            <span>{digestTail}</span>
          </code>
          <p
            className={`tokenisation__verdict tokenisation__verdict--${
              verified ? 'ok' : 'broken'
            }`}
            role="status"
          >
            {verified
              ? 'Recomputed from the stored bytes and matches'
              : 'Stored bytes no longer match the committed digest'}
          </p>
        </li>

        <li className="tokenisation__stage tokenisation__stage--asset">
          <p className="tokenisation__stage-index">3</p>
          <h3>Governed digital asset</h3>
          <dl className="tokenisation__fields">
            <div>
              <dt>Reference</dt>
              <dd>{integrity.stablePolicyReference}</dd>
            </div>
            <div>
              <dt>Product · rule</dt>
              <dd>
                {integrity.productVersion}
                <br />
                {integrity.ruleVersion}
              </dd>
            </div>
            <div>
              <dt>Trigger</dt>
              <dd>
                {integrity.triggerThreshold} {integrity.triggerUnit}
              </dd>
            </div>
            <div>
              <dt>Cover</dt>
              <dd>{formatDateRange(integrity.coverStartsAt, integrity.coverEndsAt)}</dd>
            </div>
            <div>
              <dt>State</dt>
              <dd>
                {[integrity.policyStatus, integrity.claimStatus, integrity.payoutStatus]
                  .filter(Boolean)
                  .join(' · ')}
              </dd>
            </div>
          </dl>
          <p className="tokenisation__tag tokenisation__tag--on">On ledger</p>
        </li>

        <li className="tokenisation__stage tokenisation__stage--ledger">
          <p className="tokenisation__stage-index">4</p>
          <h3>Bound to its issuing ledger</h3>
          <dl className="tokenisation__fields">
            <div>
              <dt>Backend</dt>
              <dd className="tokenisation__backend">{integrity.issuingBackend}</dd>
            </div>
            <div>
              <dt>Network</dt>
              <dd>{integrity.ledgerNetwork}</dd>
            </div>
            <div>
              <dt>Contract schema</dt>
              <dd>{integrity.contractSchemaVersion}</dd>
            </div>
            <div>
              <dt>Bound at</dt>
              <dd>{formatDateTime(integrity.boundAt)}</dd>
            </div>
          </dl>
          <p className="tokenisation__tag tokenisation__tag--immutable">
            {integrity.ledgerBindingImmutable
              ? 'Binding is immutable — changing the platform default never moves this policy'
              : 'Binding not verified'}
          </p>
        </li>
      </ol>

      <div className="tokenisation__boundary">
        <section aria-labelledby="tokenisation-on-ledger">
          <h3 id="tokenisation-on-ledger" className="tokenisation__boundary-heading tokenisation__boundary-heading--on">
            Recorded on ledger
          </h3>
          <ul>
            {integrity.onLedgerFields.map((field) => (
              <li key={field}>{field}</li>
            ))}
          </ul>
        </section>
        <section aria-labelledby="tokenisation-off-ledger">
          <h3 id="tokenisation-off-ledger" className="tokenisation__boundary-heading tokenisation__boundary-heading--off">
            Never on ledger
          </h3>
          <ul>
            {integrity.offLedgerFields.map((field) => (
              <li key={field}>{field}</li>
            ))}
          </ul>
        </section>
      </div>
    </section>
  )
}
