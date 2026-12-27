import { selectClass } from "@/components/ui/select-class";

/** Native <select> for GET filter forms; an empty value means "any". */
export function FilterSelect(props: {
  name: string;
  label: string;
  value?: string | number;
  any?: string;
  options: [string, string][];
}) {
  return (
    <label className="grid gap-1 text-sm">
      <span>{props.label}</span>
      <select name={props.name} defaultValue={props.value === undefined ? "" : String(props.value)} className={selectClass}>
        {props.any ? <option value="">{props.any}</option> : null}
        {props.options.map(([value, text]) => (
          <option key={value} value={value}>
            {text}
          </option>
        ))}
      </select>
    </label>
  );
}
