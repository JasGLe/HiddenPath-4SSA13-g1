import { FormBuilder, Validators } from '@angular/forms';

export function guideApplicationForm(fb: FormBuilder) {
  return fb.nonNullable.group({
    city: ['', [Validators.required, Validators.maxLength(100)]],
    languages: ['', [Validators.required, Validators.maxLength(200)]],
    motivation: ['', [Validators.required, Validators.maxLength(2000)]],
  });
}
