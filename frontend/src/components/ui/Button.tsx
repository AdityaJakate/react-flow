import { forwardRef, type AnchorHTMLAttributes, type ButtonHTMLAttributes, type ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { Icon, type IconName } from './Icon';

type Variant = 'primary' | 'secondary' | 'ghost' | 'danger';
type Common = { variant?: Variant; size?: 'sm' | 'md'; icon?: IconName; iconRight?: IconName; children?: ReactNode };

const cls = (v: Variant, s: string, extra?: string) => ['btn', `btn-${v}`, `btn-${s}`, extra].filter(Boolean).join(' ');

/** Forwards its ref so a caller can move focus to it. */
export const Button = forwardRef<HTMLButtonElement, Common & ButtonHTMLAttributes<HTMLButtonElement>>(function Button(
  { variant = 'secondary', size = 'md', icon, iconRight, children, className, ...rest }, ref) {
  return (
    <button ref={ref} type="button" className={cls(variant, size, className)} {...rest}>
      {icon && <Icon name={icon} size={size === 'sm' ? 14 : 16} />}
      {children && <span>{children}</span>}
      {iconRight && <Icon name={iconRight} size={size === 'sm' ? 14 : 16} />}
    </button>
  );
});

/** A link styled as a button. Internal paths use the router; https links open in a new tab. */
export function LinkButton({ to, variant = 'secondary', size = 'md', icon, iconRight, children, className, ...rest }:
  Common & { to: string } & AnchorHTMLAttributes<HTMLAnchorElement>) {
  const inner = (<>
    {icon && <Icon name={icon} size={size === 'sm' ? 14 : 16} />}
    {children && <span>{children}</span>}
    {iconRight && <Icon name={iconRight} size={size === 'sm' ? 14 : 16} />}
  </>);
  if (/^https?:\/\//.test(to)) {
    return <a href={to} target="_blank" rel="noopener noreferrer" className={cls(variant, size, className)} {...rest}>{inner}</a>;
  }
  return <Link to={to} className={cls(variant, size, className)} {...rest}>{inner}</Link>;
}

/** A button that reads as a link: for opening a row from its title, or a small action inside a sentence. */
export const TextButton = forwardRef<HTMLButtonElement, ButtonHTMLAttributes<HTMLButtonElement>>(
  function TextButton({ className, children, ...rest }, ref) {
    return <button ref={ref} type="button" className={['text-btn', className].filter(Boolean).join(' ')} {...rest}>{children}</button>;
  });
