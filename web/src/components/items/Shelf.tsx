import type { ReactNode } from 'react'
import styles from './Shelf.module.css'

interface ShelfProps {
  title?: string
  children: ReactNode
}

/** Horizontal scrolling shelf — mirrors Android's lazy row shelves. */
export function Shelf({ title, children }: ShelfProps) {
  return (
    <section className={styles.shelf}>
      {title && <h2 className={styles.title}>{title}</h2>}
      <div className={styles.row}>
        {children}
      </div>
    </section>
  )
}
